package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;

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
 * <p>仪表板与 MTR 的基础工具一起放在核心页。
 */
public final class LtedCoreItems {

    /** 物品 id：{@code mtrlte:lted_dashboard}（右键开 LTED 仪表板，仅客户端）。 */
    public static final Identifier LTED_DASHBOARD_ID = new Identifier("mtrlte", "lted_dashboard");

    private static final Identifier MTR_CORE=new Identifier("mtr","mtr_core");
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
            ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,
                            MTR_CORE))
                    .register(entries -> entries.add(dashboard));
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] lted dashboard: could not add it to the MTR core tab", t);
        }

        LteLog.LOGGER.info("[lte] lted dashboard item: {} (into {})",
                LTED_DASHBOARD_ID, MTR_CORE);
    }
}
