package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * LTED 自己的物品（{@code main} 入口，两端都注册）。
 *
 * <p>目前只有一件：{@code mtrlte:lted_dashboard}（右键开 LTED 仪表板）。物品本身<b>两端都注册</b>——
 * 只在客户端注册的物品在服务器上是「未知物品」，联机时会掉。
 *
 * <p>仪表板进 {@code mtrlte:generic_decor}「通用装饰物件」页（与城市无关的通用件那一页），
 * 位置由 {@code GenericDecorOrder} 压到第一位。原先的「LTE 工具」页签
 * （{@code mtrlte:tools}）已删除：那一页只有这一件，留着是空壳。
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

        try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.GENERIC_DECOR_TAB_ID)
                    .register(entries -> entries.add(dashboard));
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] lted dashboard: could not add the creative tab entry", t);
        }

        LteLog.LOGGER.info("[lte] lted dashboard item: {}", LTED_DASHBOARD_ID);
    }
}
