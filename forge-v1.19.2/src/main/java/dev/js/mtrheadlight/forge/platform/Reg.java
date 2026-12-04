package dev.js.mtrheadlight.forge.platform;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import dev.js.mtrheadlight.LteLog;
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
 * <p><b>创造页签</b>：1.19.2 没有 {@code CreativeModeTabEvent}（1.19.3 才有），页签仍是
 * 「构造 {@link CreativeModeTab} 子类」的老写法。Forge 1.19.2 给这个类打了两个补丁：
 * <ul>
 *   <li>{@code TABS}（运行期 {@code f_40748_}）是 <b>public 非 final</b> 的引用型静态字段；</li>
 *   <li>多了一个 {@code public CreativeModeTab(String label)} 构造器，内部走
 *       {@code addGroupSafe(-1, this)}：以当前 {@code TABS.length} 为 id，扩容数组并把自己追加进去。</li>
 * </ul>
 * 所以建实例即入表，构造顺序就是创造菜单里的顺序。{@link #tabEntries} 的回调延迟到
 * {@code fillItemList}（创造菜单每次重建都会调）再跑，语义等同 Fabric 的
 * {@code ItemGroupEvents.modifyEntriesEvent}。
 *
 * <p>{@link #installTabs()}（FMLClientSetupEvent）兜底校验 {@code TABS} 里确实有我们的实例
 * （没有就用反射 / {@code sun.misc.Unsafe} 写字段追加），把每件物品的 {@code Item#category}
 * 指到页签，并各跑一次 {@code fillItemList} 自检 + 打条目数。
 *
 * <p>页签落在第 2 页：{@code getTabPage() = id < 12 ? 0 : (id - 12) / 10 + 1}，原版 12 个页签占满第 1 页，
 * 创造界面因此自动出现 {@code < >} 翻页按钮（Forge 的这条补丁 1.18.2/1.19.2 都有）。
 *
 * <p>坑：运行期字段是 SRG 名（{@code f_41377_} / {@code f_40748_}），字符串反射在正式包里必然失败，
 * 所以这里所有反射都按<b>字段类型</b>查（{@code Item} 里唯一的 {@code CreativeModeTab} 字段、
 * {@code CreativeModeTab} 里唯一的 {@code CreativeModeTab[]} 字段），dev 与生产包通吃。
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

    private static volatile boolean installed;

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
     * Forge 的 {@code CreativeModeTab(String)} 构造器会把实例自己追加进 {@code TABS}。
     */
    public static CreativeModeTab tab(ResourceLocation id, Component title, Supplier<ItemStack> icon) {
        TabSpec spec = TAB_SPECS.computeIfAbsent(id, key -> new TabSpec());
        spec.title = title;
        spec.icon = icon;
        return instanceFor(id, spec);
    }

    /** {@code ItemGroupEvents.modifyEntriesEvent(key).register(...)} 的 Forge 侧入口。 */
    public static void tabEntries(ResourceLocation tabId, TabEntriesConsumer consumer) {
        TAB_SPECS.computeIfAbsent(tabId, key -> new TabSpec()).consumers.add(consumer);
    }

    /**
     * 兜底安装（FMLClientSetupEvent，早于创造菜单构建）：确保每个 spec 都有页签实例、实例都在
     * {@code CreativeModeTab.TABS} 里，跑一次填充拿条目并把每件物品的 {@code category} 指向页签，
     * 最后打印核对日志。
     */
    public static void installTabs() {
        if (installed) {
            return;
        }
        installed = true;
        if (TAB_SPECS.isEmpty()) {
            LteLog.LOGGER.info("[lte] creative tabs installed: 0 (no tabs registered)");
            return;
        }
        int tabs = 0;
        for (Map.Entry<ResourceLocation, TabSpec> entry : TAB_SPECS.entrySet()) {
            TabSpec spec = entry.getValue();
            CreativeModeTab tab = instanceFor(entry.getKey(), spec);
            if (tab == null) {
                continue;
            }
            if (!containsTab(tab)) {
                appendTab(tab);
            }
            // 自检：跑一遍创造界面真正会走的填充路径（含图标 supplier），出错在这里就报出来。
            NonNullList<ItemStack> probe = NonNullList.create();
            try {
                tab.fillItemList(probe);
            } catch (Throwable t) {
                LteLog.LOGGER.error("[lte] tab {} self-test failed", entry.getKey(), t);
                continue;
            }
            for (ItemStack stack : probe) {
                setItemCategory(stack.getItem(), tab);
            }
            LteLog.LOGGER.info("[lte] tab {} -> {} item(s) (page {})", entry.getKey(), probe.size(), tabPage(tab));
            LteLog.LOGGER.info("[lte] tab {} self-test: {} stack(s) would render, icon = {}",
                    entry.getKey(), probe.size(), tab.getIconItem());
            tabs++;
        }
        LteLog.LOGGER.info("[lte] creative tabs installed: {} (CreativeModeTab.TABS.length = {})",
                tabs, CreativeModeTab.TABS.length);
        logTabOrder();
    }

    /**
     * 页签在 {@code TABS} 里的真实顺序（id 由构造顺序决定，即 {@code getTabPage/getColumn} 用的那个 id）。
     */
    private static void logTabOrder() {
        List<Map.Entry<Integer, String>> order = new ArrayList<>();
        for (Map.Entry<ResourceLocation, TabSpec> entry : TAB_SPECS.entrySet()) {
            CreativeModeTab tab = entry.getValue().instance;
            if (tab != null) {
                order.add(new java.util.AbstractMap.SimpleEntry<>(tab.getId(), entry.getKey().toString()));
            }
        }
        order.sort(java.util.Comparator.comparingInt(Map.Entry::getKey));
        StringBuilder text = new StringBuilder();
        for (Map.Entry<Integer, String> tab : order) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(tab.getKey()).append('=').append(tab.getValue());
        }
        LteLog.LOGGER.info("[lte] creative tab order (id=tab): {}", text);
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

    // ------------------------------------------------------------------ 页签实例

    private static CreativeModeTab instanceFor(ResourceLocation id, final TabSpec spec) {
        if (spec.instance != null) {
            return spec.instance;
        }
        // Forge 的 public CreativeModeTab(String) → addGroupSafe(-1, this)：以 TABS.length 为 id 自追加。
        spec.instance = new CreativeModeTab(id.getPath()) {
            @Override
            public ItemStack makeIcon() {
                ItemStack stack = spec.icon == null ? null : spec.icon.get();
                return stack == null ? ItemStack.EMPTY : stack;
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
        return spec.instance;
    }

    private static boolean containsTab(CreativeModeTab tab) {
        for (CreativeModeTab existing : CreativeModeTab.TABS) {
            if (existing == tab) {
                return true;
            }
        }
        return false;
    }

    /** 兜底：把页签追加进 {@code CreativeModeTab.TABS}（正常走不到）。 */
    private static void appendTab(CreativeModeTab tab) {
        CreativeModeTab[] old = CreativeModeTab.TABS;
        CreativeModeTab[] neo = Arrays.copyOf(old, old.length + 1);
        neo[old.length] = tab;
        try {
            // Forge 把 TABS 改成了 public 非 final；reobf 后是 f_40748_，字节码写字段没问题。
            CreativeModeTab.TABS = neo;
            LteLog.LOGGER.info("[lte] appended tab {} to TABS by field write", tab.getRecipeFolderName());
            return;
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] TABS field write failed, falling back to Unsafe", t);
        }
        try {
            Field tabsField = findField(CreativeModeTab.class, CreativeModeTab[].class, true);
            if (tabsField == null) {
                throw new NoSuchFieldException("CreativeModeTab[] static field");
            }
            unsafePut(tabsField, null, neo);
            LteLog.LOGGER.info("[lte] appended tab {} to TABS by Unsafe putReference",
                    tab.getRecipeFolderName());
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not extend CreativeModeTab.TABS", t);
        }
    }

    /** {@code Item#category} 是 protected final：只能靠 Unsafe 写（普通反射在 JDK17 会抛 IllegalAccessException）。 */
    private static void setItemCategory(Item item, CreativeModeTab tab) {
        if (item == null) {
            return;
        }
        try {
            Field category = findField(Item.class, CreativeModeTab.class, false);
            if (category == null) {
                return;
            }
            if (category.get(item) == tab) {
                return;
            }
            unsafePut(category, item, tab);
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] could not re-categorise item {}: {}", item, t.toString());
        }
    }

    private static int tabPage(CreativeModeTab tab) {
        int id = tab.getId();
        return id < 12 ? 0 : (id - 12) / 10 + 1;
    }

    // ------------------------------------------------------------------ 反射 / Unsafe

    /** 按字段名（official 与 SRG 差异）不可靠，按类型找；同类型的候选只应有一个。 */
    private static Field findField(Class<?> owner, Class<?> type, boolean staticOnly) {
        Field found = null;
        for (Field field : owner.getDeclaredFields()) {
            if (field.getType() != type) {
                continue;
            }
            if (staticOnly && !Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (found != null) {
                return null; // 有歧义就放弃，别写错字段
            }
            found = field;
        }
        return found;
    }

    private static Object unsafe() throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field theUnsafe = unsafeClass.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        return theUnsafe.get(null);
    }

    /** {@code Unsafe.putReference}：static 字段目标传 null。 */
    private static void unsafePut(Field field, Object target, Object value) throws Exception {
        Object unsafe = unsafe();
        Class<?> unsafeClass = unsafe.getClass();
        boolean isStatic = Modifier.isStatic(field.getModifiers());
        if (isStatic) {
            java.lang.reflect.Method base = unsafeClass.getMethod("staticFieldBase", Field.class);
            java.lang.reflect.Method offset = unsafeClass.getMethod("staticFieldOffset", Field.class);
            java.lang.reflect.Method put = unsafeClass.getMethod("putObject", Object.class, long.class, Object.class);
            put.invoke(unsafe, base.invoke(unsafe, field), offset.invoke(unsafe, field), value);
            return;
        }
        java.lang.reflect.Method offset = unsafeClass.getMethod("objectFieldOffset", Field.class);
        java.lang.reflect.Method put = unsafeClass.getMethod("putObject", Object.class, long.class, Object.class);
        put.invoke(unsafe, target, offset.invoke(unsafe, field), value);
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
