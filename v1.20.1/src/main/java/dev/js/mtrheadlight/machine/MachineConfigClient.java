// 售票机配置面板的客户端接线：收「打开面板」的包、把「本站经过的线路」列给面板用。
package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        FareScreen.register();
        try {
            ClientPlayNetworking.registerGlobalReceiver(MachineConfigNet.CHANNEL_OPEN,
                    (client, handler, buf, responseSender) -> {
                        final BlockPos pos = buf.readBlockPos();
                        final int mode = buf.readVarInt();
                        final int source = buf.readVarInt();
                        final int custom = buf.readInt();
                        final int line = buf.readInt();
                        final int textColor = buf.readInt();
                        final String text = buf.readString(256);
                        final int displayMode = buf.readVarInt();
                        final int fitMode = buf.readVarInt();
                        final int align = buf.readVarInt();
                        final int caps = buf.readVarInt();
                        final long stationId = buf.readLong();
                        final int stationColor = buf.readInt();
                        final long lineId = buf.readLong();
                        final int kind = buf.readVarInt();
                        final boolean configured = buf.readBoolean();
                        final MachineConfig config = new MachineConfig(mode, source, custom, line,
                                textColor, text, displayMode, align, fitMode, caps,
                                stationId, stationColor, lineId);
                        client.execute(() -> client.setScreen(
                                new MachineConfigScreen(pos, config, kind, configured)));
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] machine config panel unavailable on the client", t);
        }
    }

    /**
     * 这台机器所在车站「经过的线路」（颜色 + 名字），面板里「选择线路」列表就是它。
     *
     * <p>用 {@code stationIdToRoutes} 按车站取 —— MTR 自己也是这么列线路的；取不到才退回全路线。
     */
    private static List<RouteChoice> routeChoices(final BlockPos pos) {
        final Map<Integer, RouteChoice> choices = new LinkedHashMap<>();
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
                            choices.putIfAbsent(rgb, new RouteChoice(rgb, tuple.name));
                        }
                    }
                }
            }
        } catch (final Throwable ignored) {
            // 没装 MTR / 数据没同步：下面退回全路线列表
        }
        if (choices.isEmpty()) {
            try {
                for (final mtr.data.Route route : mtr.client.ClientData.ROUTES) {
                    final int rgb = route.color & 0xFFFFFF;
                    if (rgb != 0) {
                        choices.putIfAbsent(rgb, new RouteChoice(rgb, route.name));
                    }
                }
            } catch (final Throwable ignored) {
                // 还是空：面板里线路列表就是「没有线路数据」
            }
        }
        return new ArrayList<>(choices.values());
    }
}
