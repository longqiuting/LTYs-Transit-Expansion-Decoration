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
 * <p><b>创造页签</b>：1.18.2 没有 {@code CreativeModeTabEvent}（1.19.3 才有），也没有
 * {@code ForgeRegistries.CREATIVE_MODE_TABS}。但 Forge 给 {@link CreativeModeTab} 打了两个补丁：
 * <ul>
 *   <li>{@code TABS}（运行期 {@code f_40748_}）是 <b>public 非 final</b> 的引用型静态字段；</li>
 *   <li>多了一个 {@code public CreativeModeTab(String label)} 构造器，内部走
 *       {@code addGroupSafe(-1, this)}：以当前 {@code TABS.length} 为 id，扩容数组并把自己追加进去。</li>
 * </ul>
 * 所以自建页签在 1.18.2 是真做得出来的：构造一个匿名子类实例（{@link #tab} 里做，注册顺序即页签顺序），
 * 它自己就进了 {@code TABS}；{@link #installTabs()}（FMLClientSetupEvent，早于创造菜单构建）再兜底校验一遍
 * （万一没进去就用反射 / {@code sun.misc.Unsafe} 写 {@code TABS} 字段追加），并把每件物品的
 * {@code Item#category}（运行期 {@code f_41377_}）指到对应页签。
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
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITIES, MOD_ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITIES, MOD_ID);
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MOD_ID);

    /** 排队中的页签：id → （标题、图标、条目）。LinkedHashMap：注册顺序 = 创造菜单顺序。 */
    private static final Map<ResourceLocation, TabSpec> TAB_SPECS = new LinkedHashMap<>();

    private static volatile boolean installed;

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

    /** {@code compat.FabricItemGroup.builder(id)…build()}：建一个真页签（无条目缓冲）。 */
    public static CreativeModeTab tab(ResourceLocation id, Component title, Supplier<ItemStack> icon) {
        return tab(id, title, icon, new ArrayList<>());
    }

    /**
     * 建一个真页签并登记它的条目缓冲。
     *
     * <p>{@code stacks} 是 {@code compat.ItemGroupEvents} 的活缓冲区：这里只存引用，
     * {@link #installTabs()} / 创造菜单构建时再读，所以「先 build() 再 modifyEntriesEvent」
     * 的调用顺序也能拿到全部条目。构造顺序即 {@code TABS} 追加顺序，也就是创造菜单里的顺序。
     *
     * @param stacks 活缓冲；可为 null（等同于空）
     */
    public static CreativeModeTab tab(ResourceLocation id, Component title, Supplier<ItemStack> icon,
                                      List<ItemStack> stacks) {
        TabSpec spec = TAB_SPECS.computeIfAbsent(id, key -> new TabSpec());
        spec.title = title;
        spec.icon = icon;
        if (stacks != null) {
            spec.stacks = stacks;
        }
        return instanceFor(id, spec);
    }

    /**
     * 兜底安装（FMLClientSetupEvent，早于创造菜单构建）：确保每个 spec 都有页签实例、实例都在
     * {@code CreativeModeTab.TABS} 里、每件物品的 {@code category} 指向自己的页签，并打印核对日志。
     *
     * <p>正常情况下 {@link #tab} 里的构造器已经把实例追加进 {@code TABS} 了，这里只做校验；
     * 若某个 spec 只登记了条目（{@code tabEntries} 先到）就补建实例，万一 Forge 的构造器没追加，
     * 再用反射 / {@code Unsafe} 写 {@code TABS} 追加。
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
            int items = 0;
            for (ItemStack stack : spec.stacks) {
                if (stack == null || stack.isEmpty()) {
                    continue;
                }
                items++;
                setItemCategory(stack.getItem(), tab);
            }
            LteLog.LOGGER.info("[lte] tab {} -> {} item(s) (page {})", entry.getKey(), items, tabPage(tab));
            tabs++;
            // 自检：跑一遍创造界面真正会走的填充路径（含图标 supplier），出错在这里就报出来。
            try {
                NonNullList<ItemStack> probe = NonNullList.create();
                tab.fillItemList(probe);
                LteLog.LOGGER.info("[lte] tab {} self-test: {} stack(s) would render, icon = {}",
                        entry.getKey(), probe.size(), tab.getIconItem());
            } catch (Throwable t) {
                LteLog.LOGGER.error("[lte] tab {} self-test failed", entry.getKey(), t);
            }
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

    /** FMLCommonSetupEvent：只剩日志（真页签在客户端初始化时装）。 */
    public static void onCommonSetup() {
        LteLog.LOGGER.info("[lte] {} creative tab(s) queued for installation", TAB_SPECS.size());
    }

    /** 页签顺序/内容自检用的可读视图：id → 条目数。 */
    public static Map<ResourceLocation, Integer> tabSummary() {
        Map<ResourceLocation, Integer> summary = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, TabSpec> entry : TAB_SPECS.entrySet()) {
            int items = 0;
            for (ItemStack stack : entry.getValue().stacks) {
                if (stack != null && !stack.isEmpty()) {
                    items++;
                }
            }
            summary.put(entry.getKey(), items);
        }
        return summary;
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
                for (ItemStack stack : spec.stacks) {
                    addStack(items, stack);
                }
            }
        };
        return spec.instance;
    }

    private static void addStack(NonNullList<ItemStack> items, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        for (ItemStack existing : items) {
            if (ItemStack.isSameItemSameTags(existing, stack)) {
                return;
            }
        }
        items.add(stack);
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

    private static final class TabSpec {

        private Component title;
        private Supplier<ItemStack> icon;
        private List<ItemStack> stacks = new ArrayList<>();
        private CreativeModeTab instance;
    }
}
