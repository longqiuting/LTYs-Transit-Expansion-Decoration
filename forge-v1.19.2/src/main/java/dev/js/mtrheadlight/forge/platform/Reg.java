package dev.js.mtrheadlight.forge.platform;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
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
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 注册层 shim（1.19.2）：把 java-gen（Fabric 反编译产物）里的
 * {@code Registry.register(BuiltInRegistries.X, id, value)} / {@code FabricBlockEntityTypeBuilder} /
 * {@code FabricItemGroup} / {@code ItemGroupEvents} 统一换成 Forge 的 {@link DeferredRegister}。
 *
 * <p><b>与 1.19.4 的差别只在创造页签。</b>1.19.4 有 {@code CreativeModeTabEvent.Register /
 * BuildContents}；1.19.2 没有这套事件，页签仍是「构造 {@link CreativeModeTab} 子类」的老写法：
 * <ul>
 *   <li>Forge 给 {@code CreativeModeTab} 补了 {@code public CreativeModeTab(String label)}
 *       构造器（内部 {@code addGroupSafe(-1)}，自动追加到 {@code TABS} 数组），
 *       {@code makeIcon()} 仍是抽象方法；</li>
 *   <li>{@code fillItemList(NonNullList)} 在创造菜单每次重建时调用 —— 在这里跑攒下的
 *       {@link TabEntriesConsumer}，语义等同 Fabric 的 {@code ItemGroupEvents.modifyEntriesEvent}
 *       （回调延迟到菜单构建、注册早已完成）。</li>
 * </ul>
 *
 * <p>因为页签实例在第一次 {@link #tab} 时构造、可能早于/晚于 {@link #tabEntries}，
 * 两者都按 id 复用同一个 {@link TabSpec}；{@code tabEntries} 先到就先建 spec，
 * {@code tab} 后到再补齐标题/图标并构造实例。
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

    /** 页签（注册顺序 = 创造菜单里的顺序）。 */
    private static final Map<ResourceLocation, TabSpec> TAB_SPECS = new LinkedHashMap<>();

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
        // 1.19.2 还没有 SoundEvent.createVariableRangeEvent：直接构造（Forge 的 SOUNDS 注册表负责注册）。
        SoundEvent event = new SoundEvent(id);
        SOUNDS.register(id.getPath(), () -> event);
        return event;
    }

    /**
     * {@code FabricItemGroup.builder(id).title(...).icon(...).build()} 的 1.19.2 等价物。
     *
     * <p>构造一个匿名 {@link CreativeModeTab} 子类；标题走 {@code getDisplayName()} 覆写
     * （原版构造器会把 displayName 固定成 {@code itemGroup.<label>}）。
     */
    public static CreativeModeTab tab(ResourceLocation id, Component title, Supplier<ItemStack> icon) {
        TabSpec spec = TAB_SPECS.computeIfAbsent(id, key -> new TabSpec());
        spec.title = title;
        spec.icon = icon;
        if (spec.instance == null) {
            spec.instance = new CreativeModeTab(id.getPath()) {
                @Override
                public ItemStack makeIcon() {
                    return spec.icon == null ? ItemStack.EMPTY : spec.icon.get();
                }

                @Override
                public Component getDisplayName() {
                    return spec.title == null ? super.getDisplayName() : spec.title;
                }

                @Override
                public void fillItemList(NonNullList<ItemStack> items) {
                    super.fillItemList(items);
                    spec.fill(items);
                }
            };
        }
        return spec.instance;
    }

    /** {@code ItemGroupEvents.modifyEntriesEvent(key).register(...)} 的 Forge 侧入口。 */
    public static void tabEntries(ResourceLocation tabId, TabEntriesConsumer consumer) {
        TAB_SPECS.computeIfAbsent(tabId, key -> new TabSpec()).consumers.add(consumer);
    }

    /** Fabric {@code ItemGroupEvents.ModifyEntries} 的替身：保留 {@code method_45421}（intermediary 名）。 */
    public interface TabEntries {

        List<ItemStack> getDisplayStacks();

        default void accept(ItemStack stack) {
            if (stack == null || stack.isEmpty()) {
                return;
            }
            List<ItemStack> stacks = getDisplayStacks();
            for (ItemStack existing : stacks) {
                if (ItemStack.isSameItemSameTags(existing, stack)) {
                    return;
                }
            }
            stacks.add(stack);
        }

        /** 反编译产物里的 {@code ModifyEntries#add(ItemConvertible)}（intermediary 名）。 */
        default void method_45421(ItemLike item) {
            accept(new ItemStack(item));
        }

        /** 1.19.2 compat {@code ItemGroupEvents.Entries#add(Item)}。 */
        default void add(Item item) {
            if (item != null && item != net.minecraft.world.item.Items.AIR) {
                accept(new ItemStack(item));
            }
        }

        /** 1.19.2 compat {@code ItemGroupEvents.Entries#add(Block)}。 */
        default void add(Block block) {
            if (block != null) {
                add(block.asItem());
            }
        }

        /** 1.19.2 compat {@code ItemGroupEvents.Entries#add(ItemStack)}。 */
        default void add(ItemStack stack) {
            accept(stack);
        }
    }

    /** 页签条目监听器的函数式接口（替代 Fabric 的 ItemGroupEvents.ModifyEntries 强转）。 */
    @FunctionalInterface
    public interface TabEntriesConsumer {
        void accept(TabEntries entries);
    }

    private static final class TabSpec implements TabEntries {

        private Component title;
        private Supplier<ItemStack> icon;
        private final List<TabEntriesConsumer> consumers = new ArrayList<>();
        private final List<ItemStack> stacks = new ArrayList<>();
        private CreativeModeTab instance;

        @Override
        public List<ItemStack> getDisplayStacks() {
            return stacks;
        }

        /** 创造菜单构建：清空上一轮结果，按注册顺序跑所有监听器，再并进 Forge 给的列表。 */
        void fill(NonNullList<ItemStack> items) {
            stacks.clear();
            for (TabEntriesConsumer consumer : consumers) {
                try {
                    consumer.accept(this);
                } catch (Throwable ignored) {
                    // 单个监听器出错不能打断整个创造菜单
                }
            }
            for (ItemStack stack : stacks) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                boolean duplicate = false;
                for (ItemStack existing : items) {
                    if (ItemStack.isSameItemSameTags(existing, stack)) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    items.add(stack);
                }
            }
        }
    }
}
