package dev.js.mtrheadlight.pole;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.data.Station;
import net.minecraft.core.BlockPos;

/** 车站色解析的客户端那一半（Forge / mojmap 版）：读 {@code ClientData.DATA_CACHE}。 */
final class PoleColorsClient {

    private PoleColorsClient() {
    }

    /** 只算线路色（跳过车站自带色）—— 福州售票机的「线路色」数据源。 */
    static int resolveLine(final BlockPos pos) {
        if (pos == null) {
            return 0;
        }
        final ClientCache cache = ClientData.DATA_CACHE;
        if (cache == null) {
            return 0;
        }
        final Station station = PoleColors.findStation(cache, pos, ClientData.STATIONS);
        if (station == null) {
            return 0;
        }
        return firstColour(cache, station);
    }

    static int resolve(final BlockPos pos) {
        if (pos == null) {
            return 0;
        }
        final ClientCache cache = ClientData.DATA_CACHE;
        if (cache == null) {
            return 0;
        }
        final Station station = PoleColors.findStation(cache, pos, ClientData.STATIONS);
        if (station == null) {
            return 0;
        }
        return firstColour(cache, station);
    }

    /** 服务这个车站的线路里，线路色升序取第一条非 0（与 {@link PoleColors} 的判定一致）。 */
    private static int firstColour(final ClientCache cache, final Station station) {
        final Map<Integer, ClientCache.ColorNameTuple> all =
                cache.stationIdToRoutes.get(Long.valueOf(station.id));
        if (all == null || all.isEmpty()) {
            return 0;
        }
        final List<Integer> colours = new ArrayList<>(all.keySet());
        colours.sort(Integer::compareTo);
        for (final Integer colour : colours) {
            if (colour != null && (colour.intValue() & 0xFFFFFF) != 0) {
                return colour.intValue() & 0xFFFFFF;
            }
        }
        return 0;
    }
}
