// 三个「本地标志块」的注册：厦门 / 角美 / LTE 各一块，方块与物品同 id。
package dev.js.mtrheadlight.logo;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.Material;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * 三个标志方块的注册入口（两端都要跑）。
 *
 * <table border="1">
 *   <caption>方块 / 贴图 / 页签</caption>
 *   <tr><th>id</th><th>贴图</th><th>进哪个页签</th></tr>
 *   <tr><td>{@code mtrlte:xiamen_logo}</td><td>{@code block/xiamen_logo}</td>
 *       <td>{@code mtrlte:core}「厦门风格物件」</td></tr>
 *   <tr><td>{@code mtrlte:jiaomei_logo}</td><td>{@code block/jiaomei_logo}</td>
 *       <td>{@code mtrlte:core}「厦门风格物件」</td></tr>
 *   <tr><td>{@code mtrlte:lte_logo}</td><td>{@code block/lte_logo}</td>
 *       <td>{@code mtrlte:generic_decor}「通用装饰物件」</td></tr>
 * </table>
 *
 * <p>与 1.20.1 的 {@code logo.LogoObjects}（LTE / 角美）＋ {@code XiamenLogoBlock} 口径一致：
 * 同一个 {@link LogoBlock} 类实例化多次，属性逐字照抄 MTR 的 {@code mtr:logo}
 * （{@code requiresTool() + hardness(2.0F) + luminance(10)}，另加 {@code mapColor(IRON_GRAY)}）。
 *
 * <p>1.19.4 的 {@code ItemGroup} 不在注册表里，页签条目走 {@code modifyEntriesEvent(Identifier)}；
 * 页签本身由 {@link XiamenObjects#register()} 先建好（入口里的调用顺序保证）。
 */
public final class LogoObjects {

    /** 模组命名空间。 */
    public static final String NAMESPACE = XiamenObjects.NAMESPACE;

    /** 厦门地铁标志：{@code mtrlte:xiamen_logo}（「厦门风格物件」页签）。 */
    public static final Identifier XIAMEN_ID = new Identifier(NAMESPACE, "xiamen_logo");

    /** 角美地铁标志：{@code mtrlte:jiaomei_logo}（「厦门风格物件」页签）。 */
    public static final Identifier JIAOMEI_ID = new Identifier(NAMESPACE, "jiaomei_logo");

    /** LTE 自己的标志：{@code mtrlte:lte_logo}（「通用装饰物件」页签）。 */
    public static final Identifier LTE_ID = new Identifier(NAMESPACE, "lte_logo");

    private static LogoBlock xiamenLogo;
    private static LogoBlock jiaomeiLogo;
    private static LogoBlock lteLogo;
    private static Item xiamenItem;
    private static Item jiaomeiItem;
    private static Item lteItem;
    private static boolean registered;

    private LogoObjects() {
    }

    public static LogoBlock xiamenLogo() {
        return xiamenLogo;
    }

    public static LogoBlock jiaomeiLogo() {
        return jiaomeiLogo;
    }

    public static LogoBlock lteLogo() {
        return lteLogo;
    }

    public static Item lteItem() {
        return lteItem;
    }

    /** 方块 + 物品 + 页签条目；两端入口各调一次。幂等。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        xiamenLogo = registerBlock(XIAMEN_ID);
        xiamenItem = registerItem(XIAMEN_ID, xiamenLogo);
        jiaomeiLogo = registerBlock(JIAOMEI_ID);
        jiaomeiItem = registerItem(JIAOMEI_ID, jiaomeiLogo);
        lteLogo = registerBlock(LTE_ID);
        lteItem = registerItem(LTE_ID, lteLogo);

        try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.CORE_TAB_ID)
                    .register(entries -> {
                        entries.add(xiamenItem);
                        entries.add(jiaomeiItem);
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] logo blocks: could not add to the core tab", t);
        }
        try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.GENERIC_DECOR_TAB_ID)
                    .register(entries -> entries.add(lteItem));
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] logo blocks: could not add to the generic decor tab", t);
        }

        LteLog.LOGGER.info("[lte] logo blocks: {} / {} / {}", XIAMEN_ID, JIAOMEI_ID, LTE_ID);
    }

    /** 设置逐字照抄 MTR 的 {@code Blocks.LOGO}（见类注释）。 */
    private static LogoBlock registerBlock(final Identifier id) {
        return Registry.register(Registries.BLOCK, id, new LogoBlock(AbstractBlock.Settings.of(Material.METAL)
                .mapColor(MapColor.IRON_GRAY)
                .requiresTool()
                .strength(2.0F)
                .luminance(state -> 10)));
    }

    private static Item registerItem(final Identifier id, final LogoBlock block) {
        return Registry.register(Registries.ITEM, id, new BlockItem(block, new Item.Settings()));
    }
}
