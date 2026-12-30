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

    /**
     * 界面里改完：先按编码后的整包大小检查，确认不超过 C2S 自定义载荷 32767 字节上限后
     * 才乐观写本地、再整份发 C2S（服务端拒绝时会推快照回来改回去）。
     *
     * <p>超过上限时<b>拒绝并保留旧配置</b>：不发包、也不覆盖本地镜像（返回 {@code false}），
     * 否则原版构造 {@code CustomPayloadC2SPacket} 时会抛
     * {@code IllegalArgumentException: Payload may not be larger than 32767 bytes}，
     * 被这里的 catch 吞掉后本地已经乐观生效、服务端却没收到 → 下一次快照把它悄悄冲掉。
     *
     * @return {@code true} = 已接受（写出本地镜像，能发包时已发出）；{@code false} = 整包超限被拒，旧配置保留
     */
    public static boolean save(final DashboardSettings s) {
        final DashboardSettings copy = s == null ? new DashboardSettings() : s.copy();
        copy.clamp();
        final net.minecraft.network.PacketByteBuf packet;
        try {
            packet = DashboardNet.savePacket(copy);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] dashboard: could not encode the save packet; keeping the previous settings", t);
            return false;
        }
        if (packet.readableBytes() > DashboardNet.MAX_SAVE_PACKET_BYTES) {
            LteLog.LOGGER.warn("[lte] dashboard: save packet too large ({} bytes > {}), keeping the previous settings",
                    packet.readableBytes(), DashboardNet.MAX_SAVE_PACKET_BYTES);
            return false;
        }
        DashboardCache.set(copy);
        try {
            if (ClientPlayNetworking.canSend(DashboardNet.ID)) {
                ClientPlayNetworking.send(DashboardNet.ID, packet);
            }
        } catch (final Throwable ignored) {
            // 发包失败：本地这份已经生效，下一次快照会覆盖。
        }
        return true;
    }
}
