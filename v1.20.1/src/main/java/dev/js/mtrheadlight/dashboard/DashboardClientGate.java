// 客户端本地「能不能打开仪表板」判定（只由客户端反射调用，服务端不加载）。
package dev.js.mtrheadlight.dashboard;

import net.minecraft.client.MinecraftClient;

public final class DashboardClientGate {

    private DashboardClientGate() {
    }

    /** 当前玩家能否打开 LTED 仪表板（快照 + 本地 OP 等级 / 单人放行）。 */
    public static boolean canOpen() {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) {
            return true;
        }
        return DashboardRules.canOpenClient(client.player, client.isInSingleplayer());
    }
}
