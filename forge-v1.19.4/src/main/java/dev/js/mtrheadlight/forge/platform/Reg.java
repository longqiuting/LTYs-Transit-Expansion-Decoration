package dev.js.mtrheadlight.forge.platform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.event.CreativeModeTabEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 注册层 shim（1.19.4）：把 java-gen（Fabric 反编译产物）里的
 * {@code Registry.register(BuiltInRegistries.X, id, value)} / {@code FabricBlockEntityTypeBuilder} /
 * {@code FabricItemGroup} / {@code ItemGroupEvents} 统一换成 Forge 的 {@link DeferredRegister}。
 *
 * <p>与 1.20.1 的差别只有创造页签：1.19.4 还没有 {@code Registries.CREATIVE_MODE_TAB}
 * 这个注册表，页签由 {@link CreativeModeTabEvent.Register} 在
 * {@code RegisterEvent} 全部跑完、注册表冻结之后统一创建（{@code GameData#postRegisterEvents}
 * → {@code CreativeModeTabRegistry#fireCollectionEvent}）。所以：
 * <ul>
 *   <li>{@link #tab(ResourceLocation, Component, Supplier)} 只把（id, 标题, 图标）排队，
 *       返回一个本地构造的占位实例 —— java-gen 里这个返回值只被存着，没有人用；
 *       真正的实例在 {@code CreativeModeTabEvent.Register} 里创建并记进 {@link #TAB_INSTANCES}；</li>
 *   <li>{@link #onBuildTabContents(CreativeModeTabEvent.BuildContents)} 按<b>实例身份</b>认领
 *       自己建的页签（1.19.4 的页签不在注册表里，没有 id 可查），再把攒下的条目灌进去。</li>
 * </ul>
 */
public final class Reg {

    public static final String MOD_ID = "mtrlte";

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MOD_ID);
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MOD_ID);

    /** 排队中的页签（注册顺序 = 创造菜单里的顺序）。 */
    private static final Map<ResourceLocation, TabSpec> TAB_SPECS = new LinkedHashMap<>();
    /** 已经创建出来的页签实例 → 条目队列。 */
    private static final Map<CreativeModeTab, TabContents> TAB_CONTENTS = new LinkedHashMap<>();

    private Reg() {
    }

    /** 把 5 个 DeferredRegister 挂到 mod 事件总线上（mod 构造器里调用一次）。 */
    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
    }

    public static <T extends Block> T block(ResourceLocation id, T block) {
        BLOCKS.register(id.getPath(), () -> block);
        return block;
    }

    public static <T extends Item> T item(ResourceLocation id, T item) {
        ITEMS.register(id.getPath(), () -> item);
        return item;
    }

    /** {@code FabricBlockEntityTypeBuilder.create(...).build()} 的 Forge 等价物。 */
    public static <T extends BlockEntity> BlockEntityType<T> blockEntityType(
            ResourceLocation id, BlockEntityType.BlockEntitySupplier<T> factory, Block... blocks) {
        BlockEntityType<T> type = BlockEntityType.Builder.of(factory, blocks).build(null);
        BLOCK_ENTITIES.register(id.getPath(), () -> type);
        return type;
    }

    /** {@code FabricEntityTypeBuilder.create(category, factory).dimensions(...).track...build()} 的 1:1 映射。 */
    public static <T extends Entity> EntityType<T> entityType(
            ResourceLocation id, EntityType.EntityFactory<T> factory, MobCategory category,
            float width, float height, int trackingRange, int updateInterval) {
        EntityType<T> type = EntityType.Builder.of(factory, category)
                .sized(width, height)
                .clientTrackingRange(trackingRange)
                .updateInterval(updateInterval)
                .build(id.getPath());
        ENTITIES.register(id.getPath(), () -> type);
        return type;
    }

    public static SoundEvent sound(ResourceLocation id) {
        SoundEvent event = SoundEvent.createVariableRangeEvent(id);
        SOUNDS.register(id.getPath(), () -> event);
        return event;
    }

    /**
     * {@code FabricItemGroup.builder(id).title(...).icon(...).build()} 的 1.19.4 等价物。
     *
     * <p>返回值只是占位：真正的页签实例由 {@link CreativeModeTabEvent.Register} 创建
     * （1.19.4 的页签不在注册表里，构造期拿不到）。
     */
    public static CreativeModeTab tab(ResourceLocation id, Component title, Supplier<ItemStack> icon) {
        // 页签可能已被 tabEntries 提前占位（XiamenObjects 在 RegionalTabs 之前注册，
        // 它的深圳屏蔽门那一套就是先排进 mtrlte:shenzhen 的）。这里必须把已排队的消费者
        // 接过来，不能整条替换 —— 否则先登记的条目会被静默丢掉，页签只剩后来加的 logo/贴墙标。
        TabSpec spec = new TabSpec(title, icon);
        TabSpec prior = TAB_SPECS.get(id);
        if (prior != null) {
            spec.consumers.addAll(prior.consumers);
        }
        TAB_SPECS.put(id, spec);
        // displayItems 必须非空：Forge 只负责「往里加」，不会补默认生成器。
        // 1.19.4 的 builder 要显式给 (Row, column)，与 CreativeModeTabRegistry 内部一致。
        return CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                .title(title)
                .icon(icon)
                .displayItems((parameters, output) -> {
                })
                .build();
    }

    /** {@code ItemGroupEvents.modifyEntriesEvent(key).register(...)} 的 Forge 侧入口。 */
    public static void tabEntries(ResourceLocation tabId, TabEntriesConsumer consumer) {
        TabSpec spec = TAB_SPECS.get(tabId);
        if (spec == null) {
            // 页签还没建（调用顺序不该发生）：先记在 id 上，建完后补灌。
            spec = new TabSpec(Component.empty(), () -> ItemStack.EMPTY);
            TAB_SPECS.put(tabId, spec);
        }
        spec.consumers.add(consumer);
    }

    /** mod 总线监听器：把排队的页签交给 Forge 创建（{@code GameData#postRegisterEvents} 之后）。 */
    public static void onRegisterTabs(CreativeModeTabEvent.Register event) {
        for (Map.Entry<ResourceLocation, TabSpec> entry : TAB_SPECS.entrySet()) {
            ResourceLocation id = entry.getKey();
            TabSpec spec = entry.getValue();
            try {
                CreativeModeTab tab = event.registerCreativeModeTab(id,
                        builder -> builder.title(spec.title)
                                .icon(spec.icon)
                                .displayItems((parameters, output) -> {
                                }));
                TabContents contents = new TabContents();
                contents.consumers.addAll(spec.consumers);
                TAB_CONTENTS.put(tab, contents);
            } catch (Throwable ignored) {
                // 单个页签建不出来不影响其它内容
            }
        }
    }

    /** mod 总线监听器：把攒下来的页签条目灌进 Forge 的页签构建事件。 */
    public static void onBuildTabContents(CreativeModeTabEvent.BuildContents event) {
        TabContents tab = TAB_CONTENTS.get(event.getTab());
        if (tab == null) {
            return;
        }
        tab.build();
        for (ItemStack stack : tab.stacks) {
            event.accept(stack);
        }
    }

    /** Fabric {@code ItemGroupEvents.ModifyEntries} 的替身：既保留 {@code method_45421}，也实现 {@code Output}。 */
    public interface TabEntries extends CreativeModeTab.Output {

        List<ItemStack> getDisplayStacks();

        /** 反编译产物里的 {@code ModifyEntries#add(ItemConvertible)}（intermediary 名）。 */
        default void method_45421(ItemLike item) {
            accept(new ItemStack(item));
        }

        @Override
        default void accept(ItemStack stack, CreativeModeTab.TabVisibility visibility) {
            List<ItemStack> stacks = getDisplayStacks();
            for (ItemStack existing : stacks) {
                if (ItemStack.isSameItemSameTags(existing, stack)) {
                    return;
                }
            }
            stacks.add(stack);
        }
    }

    /** 页签条目监听器的函数式接口（替代 Fabric 的 ItemGroupEvents.ModifyEntries 强转）。 */
    @FunctionalInterface
    public interface TabEntriesConsumer {
        void accept(TabEntries entries);
    }

    private static final class TabSpec {

        private final Component title;
        private final Supplier<ItemStack> icon;
        private final List<TabEntriesConsumer> consumers = new ArrayList<>();

        private TabSpec(Component title, Supplier<ItemStack> icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    private static final class TabContents implements TabEntries {

        private final List<TabEntriesConsumer> consumers = new ArrayList<>();
        private final List<ItemStack> stacks = new ArrayList<>();

        @Override
        public List<ItemStack> getDisplayStacks() {
            return stacks;
        }

        void build() {
            stacks.clear();
            for (TabEntriesConsumer consumer : consumers) {
                consumer.accept(this);
            }
        }
    }
}
