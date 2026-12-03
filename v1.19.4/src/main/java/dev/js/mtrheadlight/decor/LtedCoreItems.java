package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.TabIcons;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * LTED 自己的物品与创造页签（{@code main} 入口，两端都注册）。
 *
 * <p>目前只有一件：{@code mtrlte:lted_dashboard}（右键开 LTED 仪表板）。物品本身<b>两端都注册</b>——
 * 只在客户端注册的物品在服务器上是「未知物品」，联机时会掉。
 *
 * <p>1.19.4 的 {@code ItemGroup} 不在注册表里：{@code FabricItemGroup.builder(Identifier).build()}
 * 会自行登记，{@code ItemGroupEvents.modifyEntriesEvent} 也只吃 {@link Identifier}（与
 * {@code XiamenObjects} 的页签同一套写法）。
 */
public final class LtedCoreItems {

    /** 物品 id：{@code mtrlte:lted_dashboard}（右键开 LTED 仪表板，仅客户端）。 */
    public static final Identifier LTED_DASHBOARD_ID = new Identifier("mtrlte", "lted_dashboard");

    /** 页签 id：{@code mtrlte:tools}（「LTE 工具」，现在只放仪表板）。 */
    public static final Identifier TOOLS_TAB_ID = new Identifier("mtrlte", "tools");

    private static LtedDashboardItem dashboard;
    private static ItemGroup toolsTab;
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

        // 页签图标：不是本页签里的物品，而是一个只画图标的物品（见 TabIcons 的类注释）。
        TabIcons.register();
        toolsTab = FabricItemGroup.builder(TOOLS_TAB_ID)
                .displayName(Text.translatable("itemGroup.mtrlte.tools"))
                .icon(() -> new ItemStack(TabIcons.tools()))
                .build();
        ItemGroupEvents.modifyEntriesEvent(TOOLS_TAB_ID)
                .register(entries -> entries.add(dashboard));

        LteLog.LOGGER.info("[lte] lted dashboard item: {}", LTED_DASHBOARD_ID);
    }

    /** 页签在客户端的那一份（调试 / 其它模组想往里加东西时用）。 */
    public static ItemGroup tab() {
        return toolsTab;
    }
}
