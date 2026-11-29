// 售票机配置面板的客户端接线：收「打开面板」的包、把线路色列给面板用。
package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 面板的客户端入口（幂等，任何客户端初始化阶段都能调）。 */
public final class MachineConfigClient {

    private static boolean initialised;

    private MachineConfigClient() {
    }

    public static void init() {
        if (initialised) {
            return;
        }
        initialised = true;
        try {
            ClientPlayNetworking.registerGlobalReceiver(MachineConfigNet.CHANNEL_OPEN,
                    (client, handler, buf, responseSender) -> {
                        final BlockPos pos = buf.readBlockPos();
                        final int mode = buf.readVarInt();
                        final int source = buf.readVarInt();
                        final int custom = buf.readInt();
                        final int line = buf.readInt();
                        final String text = buf.readString(128);
                        final boolean scroll = buf.readBoolean();
                        final int caps = buf.readVarInt();
                        final MachineConfig config = new MachineConfig(mode, source, custom, line,
                                text, scroll, caps);
                        client.execute(() -> client.setScreen(
                                new MachineConfigScreen(pos, config, lineColors(pos))));
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] machine config panel unavailable on the client", t);
        }
    }

    /**
     * 这台机器所在车站「经过的线路」的颜色（面板上「线路色」那排色块）。
     *
     * <p>用 {@code stationIdToRoutes} 按车站取，而不是把整个世界所有线路都列出来 —— 之前那样
     * 几百条线全塞进面板，机器所在站一条都不显眼，等于没有入口。
     *
     * @param pos 机器（上半段）的坐标，用来反查站台 → 车站
     */
    private static List<Integer> lineColors(final net.minecraft.util.math.BlockPos pos) {
        final Set<Integer> colors = new LinkedHashSet<>();
        try {
            final long platformId = mtr.data.RailwayData.getClosePlatformId(
                    mtr.client.ClientData.PLATFORMS, mtr.client.ClientData.DATA_CACHE, pos, 5, 3, 3);
            final mtr.data.Station station = platformId == 0L ? null
                    : mtr.client.ClientData.DATA_CACHE.platformIdToStation.get(platformId);
            if (station != null) {
                final var routes = mtr.client.ClientData.DATA_CACHE.stationIdToRoutes.get(station.id);
                if (routes != null) {
                    for (final var tuple : routes.values()) {
                        final int rgb = tuple.color & 0xFFFFFF;
                        if (rgb != 0) {
                            colors.add(rgb);
                        }
                    }
                }
            }
        } catch (final Throwable ignored) {
            // 没装 MTR / 数据没同步：下面退回全路线列表
        }
        if (colors.isEmpty()) {
            try {
                for (final mtr.data.Route route : mtr.client.ClientData.ROUTES) {
                    final int rgb = route.color & 0xFFFFFF;
                    if (rgb != 0) {
                        colors.add(rgb);
                    }
                    if (colors.size() >= 8) {
                        break;
                    }
                }
            } catch (final Throwable ignored) {
                // 还是空：面板上就不显示色块
            }
        }
        return new ArrayList<>(colors);
    }
}
