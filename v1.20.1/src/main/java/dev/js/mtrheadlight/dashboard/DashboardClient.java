// 仪表板全局配置的客户端接收器（只收快照，写进 DashboardCache）。
package dev.js.mtrheadlight.dashboard;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public final class DashboardClient {

    private static boolean registered;

    private DashboardClient() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            ClientPlayNetworking.registerGlobalReceiver(DashboardNet.ID, (client, handler, buf, sender) -> {
                final DashboardSettings settings;
                try {
                    if (buf.readByte() != DashboardNet.KIND_SNAPSHOT) {
                        return;
                    }
                    settings = DashboardSettings.readBuf(buf);
                } catch (final Throwable t) {
                    LteLog.LOGGER.warn("[lte] dashboard: bad snapshot packet", t);
                    return;
                }
                client.execute(() -> DashboardCache.set(settings));
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] dashboard: could not register the client receiver", t);
        }
        try {
            ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> DashboardCache.clear());
        } catch (final Throwable ignored) {
            // 清不掉最多是上一台的配置还留着，下次收到快照就覆盖。
        }
    }

    /** 界面里改完：先乐观写本地，再整份发 C2S（服务端拒绝时会推快照回来改回去）。 */
    public static void save(final DashboardSettings s) {
        final DashboardSettings copy = s == null ? new DashboardSettings() : s.copy();
        DashboardCache.set(copy);
        try {
            if (ClientPlayNetworking.canSend(DashboardNet.ID)) {
                ClientPlayNetworking.send(DashboardNet.ID, DashboardNet.savePacket(copy));
            }
        } catch (final Throwable ignored) {
            // 发包失败：本地这份已经生效，下一次快照会覆盖。
        }
    }
}
