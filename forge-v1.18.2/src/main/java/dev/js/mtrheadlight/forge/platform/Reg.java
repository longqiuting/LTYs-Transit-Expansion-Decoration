package dev.js.mtrheadlight.forge.platform;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import dev.js.mtrheadlight.LteLog;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 注册层 shim（1.18.2）：把 java-gen（Fabric 反编译产物）里的
 * {@code Registry.register(Registry.X, id, value)} / {@code FabricBlockEntityTypeBuilder} /
 * {@code compat.FabricItemGroup} 统一换成 Forge 的 {@link DeferredRegister}。
 *
 * <p><b>与 1.19.4 的差别</b>：1.18.2 没有创造页签注册表，也没有
 * {@code CreativeModeTabEvent}（那是 1.19.3 才加的），{@code CreativeModeTab.TABS} 是写死的 12 个原版页签。
 * 所以自建页签在 1.18.2 Forge 上做不出来：{@link #tab} 只记下（id, 标题, 图标, 条目），
 * 等所有物品注册完（{@link #onCommonSetup()}）再把这些物品的 {@code Item#category} 指到原版
 * 「装饰方块」页签（反射写 protected final 字段，失败只记 debug 日志）。物品本身用
 * {@code /give mtrlte:xxx} 或 JEI 都能拿到。
 */
public final class Reg {

    public static final String MOD_ID = "mtrlte";

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITIES, MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITIES, MOD_ID);
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MOD_ID);

    /** 排队中的页签：id → （标题、图标、条目列表——compat.ItemGroupEvents 的活缓冲区）。 */
    private static final Map<ResourceLocation, TabSpec> TAB_SPECS = new LinkedHashMap<>();

    private Reg() {
    }

    /** 把 5 个 DeferredRegister 挂到 mod 事件总线上（mod 构造器里调用一次）。
     *
     * <p>1.18.2 的注册走 {@link net.minecraft.core.Registry#register} 直写（见下），
     * DeferredRegister 只留作历史入口，保持调用方不需改动。
     */
    public static void register(IEventBus bus) {
        // no-op: 1.18.2 在 RegistryEvent 窗口内直接写注册表
    }

    public static <T extends Block> T block(ResourceLocation id, T block) {
        block.setRegistryName(id);
        ForgeRegistries.BLOCKS.register(block);
        return block;
    }

    public static <T extends Item> T item(ResourceLocation id, T item) {
        item.setRegistryName(id);
        ForgeRegistries.ITEMS.register(item);
        return item;
    }

    /** {@code FabricBlockEntityTypeBuilder.create(factory, blocks…).build()} 的 Forge 等价物。 */
    public static <T extends BlockEntity> BlockEntityType<T> blockEntityType(
            ResourceLocation id, BlockEntityType.BlockEntitySupplier<T> factory, Block... blocks) {
        BlockEntityType<T> type = BlockEntityType.Builder.of(factory, blocks).build(null);
        type.setRegistryName(id);
        ForgeRegistries.BLOCK_ENTITIES.register(type);
        return type;
    }

    /**
     * {@code FabricEntityTypeBuilder.create(category, factory).dimensions(...).track…build()} 的 1:1 映射。
     *
     * <p>{@code factory} 故意是 raw：反编译产物传的是 {@code Foo::new}，它的构造器参数是
     * {@code EntityType<? extends Foo>}，1.18.2 的 javac 没法把方法引用推断进
     * {@code EntityFactory<T>}（T 被限定成 Entity）。raw 后由 {@code Builder.of} 做一次 unchecked 绑定。
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <T extends Entity> EntityType<T> entityType(
            ResourceLocation id, EntityType.EntityFactory factory, MobCategory category,
            float width, float height, int trackingRange, int updateInterval) {
        EntityType<T> type = (EntityType<T>) (EntityType) EntityType.Builder.of(factory, category)
                .sized(width, height)
                .clientTrackingRange(trackingRange)
                .updateInterval(updateInterval)
                .build(id.getPath());
        type.setRegistryName(id);
        ForgeRegistries.ENTITIES.register(type);
        return type;
    }

    /** {@code Registry.register(Registry.SOUND_EVENT, id, new SoundEvent(id))} 的 1.18.2 写法。 */
    public static SoundEvent sound(ResourceLocation id) {
        SoundEvent event = new SoundEvent(id);
        event.setRegistryName(id);
        ForgeRegistries.SOUND_EVENTS.register(event);
        return event;
    }

    /** {@code compat.FabricItemGroup.builder(id)…build()}：1.18.2 建不出真页签，只登记条目。 */
    public static CreativeModeTab tab(ResourceLocation id, Component title, Supplier<ItemStack> icon) {
        return tab(id, title, icon, new ArrayList<>());
    }

    /**
     * @param stacks compat.ItemGroupEvents 的活缓冲区；此处只存引用，{@link #onCommonSetup()} 时再读，
     *               所以「先 build() 再 modifyEntriesEvent」的调用顺序也能拿到全部条目。
     */
    public static CreativeModeTab tab(ResourceLocation id, Component title, Supplier<ItemStack> icon,
                                      List<ItemStack> stacks) {
        TAB_SPECS.put(id, new TabSpec(title, icon, stacks));
        return null;
    }

    /** mod 总线监听器（FMLCommonSetupEvent）：把页签条目挂到原版「装饰方块」页签。 */
    public static void onCommonSetup() {
        int tabs = 0;
        int items = 0;
        for (Map.Entry<ResourceLocation, TabSpec> entry : TAB_SPECS.entrySet()) {
            TabSpec spec = entry.getValue();
            if (spec.stacks == null || spec.stacks.isEmpty()) {
                continue;
            }
            tabs++;
            for (ItemStack stack : spec.stacks) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                if (retab(stack.getItem())) {
                    items++;
                }
            }
            LteLog.LOGGER.debug("[lte] tab {} → {} items", entry.getKey(), spec.stacks.size());
        }
        LteLog.LOGGER.info("[lte] creative tabs folded into decorations: {} tab(s), {} item(s)", tabs, items);
    }

    private static boolean retab(Item item) {
        try {
            Field field = Item.class.getDeclaredField("category");
            field.setAccessible(true);
            field.set(item, CreativeModeTab.TAB_DECORATIONS);
            return true;
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] could not re-categorise item {}: {}", item, t.toString());
            return false;
        }
    }

    private static final class TabSpec {

        private final Component title;
        private final Supplier<ItemStack> icon;
        private final List<ItemStack> stacks;

        private TabSpec(Component title, Supplier<ItemStack> icon, List<ItemStack> stacks) {
            this.title = title;
            this.icon = icon;
            this.stacks = stacks;
        }
    }
}
