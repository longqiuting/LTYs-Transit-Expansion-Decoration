package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

/**
 * LTED 自己的物品（{@code main} 入口，两端都注册）。
 *
 * <p>只有一件：{@code mtrlte:lted_dashboard}（右键开 LTED 仪表板）。物品本身<b>两端都注册</b>——
 * 只在客户端注册的物品在服务器上是「未知物品」，联机时会掉。
 *
 * <h2>进「通用装饰物件」页签的第一位</h2>
 * <p>以前它自己占一页「LTED 工具」（{@code mtrlte:tools}），那个页签 id 与图标物品 {@code tab_tools}
 * 都是只为这一页存在的。按用户要求<b>这一页已经删掉</b>（页签 id、标题键、图标物品 / 模型 / 贴图 / lang
 * 一并移除），仪表板改为进 {@code mtrlte:generic_decor}「通用装饰物件」。
 *
 * <p>页签内的最终顺序（仪表板第一件、MSD 转角栏杆排在挂墙扶手之后 …）由
 * {@link GenericDecorOrder#pin()} 在所有模块注册完之后统一排，这里只负责把条目加进页签。
 */
public final class LtedCoreItems {

    /** 物品 id：{@code mtrlte:lted_dashboard}（右键开 LTED 仪表板，仅客户端）。 */
    public static final Identifier LTED_DASHBOARD_ID = new Identifier("mtrlte", "lted_dashboard");

    private static LtedDashboardItem dashboard;
    private static boolean registered;

    private LtedCoreItems() {
    }

    public static LtedDashboardItem dashboard() {
        return dashboard;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        dashboard = Registry.register(Registries.ITEM, LTED_DASHBOARD_ID,
                new LtedDashboardItem(new Item.Settings().maxCount(1)));

        // 进「通用装饰物件」页签（这一页由 XiamenObjects 建好；最终顺序见 GenericDecorOrder）。
        try {
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            XiamenObjects.GENERIC_DECOR_TAB_ID))
                    .register(entries -> entries.add(dashboard));
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] lted dashboard: could not add it to the generic decor tab", t);
        }

        LteLog.LOGGER.info("[lte] lted dashboard item: {} (into {})",
                LTED_DASHBOARD_ID, XiamenObjects.GENERIC_DECOR_TAB_ID);
    }
}
