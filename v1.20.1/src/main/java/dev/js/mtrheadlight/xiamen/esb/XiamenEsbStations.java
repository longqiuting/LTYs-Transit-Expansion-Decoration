// 服务端：从「按钮坐标」绑到一个 MTR 站台（platformId），再把这个站台的轨道整理成可比较的集合。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import mtr.data.AreaBase;
import mtr.data.DataCache;
import mtr.data.Platform;
import mtr.data.RailwayData;
import mtr.data.Station;
import mtr.path.PathData;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * 「这块按钮绑在哪个站台、这个站台有哪些轨道」—— 选车逻辑的站台一侧。
 *
 * <h2>按站台，不按车站</h2>
 * <p>一个车站常有多个站台（上下行 / 多条线），按车站会把同站别的站台、别的方向的列车一起扣住。
 * 现在按钮只绑<b>一个</b> {@code platformId}，与 PSL 方块实体（{@code PslBlockEntity#bindPlatform}）
 * 完全同一套定位方式：
 * <ol>
 *   <li>{@code RailwayData.getClosePlatformId(data.platforms, data.dataCache, pos, 8, 6, 6)}
 *       —— 近距离查找（按钮贴墙，坐标本身往往不是站台方块）；</li>
 *   <li>为 0 时退回 {@code RailwayData.getPlatformByPos(data.platforms, pos)}（精确匹配）。</li>
 * </ol>
 * 两个都找不到就返回 {@code null}（调用方据此「一辆车都不停」）。
 *
 * <h2>javap 取证（MTR 3.6.7 named jar）</h2>
 * <ul>
 *   <li>{@code mtr.data.Platform extends SavedRailBase}：站台本体是两个端点位置，
 *       {@code getMidPos()} / {@code getOrderedPositions(...)}；名字是 {@code platform.name}。</li>
 *   <li>{@code mtr.data.DataCache#platformIdToStation}（{@code Map<Long, Station>}）：
 *       MTR 自己算好的「站台 id → 车站」映射，站名从这里取（只用于提示 / 日志）。</li>
 *   <li>{@code mtr.path.PathData#savedRailBaseId}：这一段轨道属于哪个站台 / 车辆段股道
 *       （站台段等于 {@code Platform#id}）；{@code PathData#getRailProduct()} 是
 *       「两个端点坐标 → 无序 UUID」，可以当轨道身份用。</li>
 * </ul>
 *
 * <h2>判定</h2>
 * <p>列车 path 里只要有一段
 * {@code savedRailBaseId == platformId}（主判据）<b>或</b>
 * {@code getRailProduct() ∈ 本站台轨道集合}（备用判据，站台 id 对不上时兜底），
 * 就算「途经本站台」。
 */
public final class XiamenEsbStations {

    /** 近距离找站台的水平半径（格）—— 与 PSL 一致。 */
    public static final int CLOSE_RADIUS = 8;
    /** 近距离找站台的垂直半径（格）—— 与 PSL 一致。 */
    public static final int CLOSE_VERTICAL = 6;
    /** 近距离找站台的水平（横向）容差（格）—— 与 PSL 一致。 */
    public static final int CLOSE_HORIZONTAL = 6;

    private XiamenEsbStations() {
    }

    /** 定位结果：一个站台（+ 它所属的车站，仅供提示 / 日志）。 */
    public record Resolved(@Nullable Station station, Platform platform, Set<Long> platformIds,
                           Set<UUID> platformRails) {

        /** 绑定到的站台 id。 */
        public long platformId() {
            return this.platform.id;
        }

        /** 提示里方括号中的名字：优先站名，没有站就退站台名。 */
        public String name() {
            if (this.station != null && this.station.name != null && !this.station.name.isBlank()) {
                return this.station.name;
            }
            final String platform = this.platformName();
            return platform.isEmpty() ? "未命名车站" : platform;
        }

        /** 站台名（可能为空串）。 */
        public String platformName() {
            return this.platform.name == null || this.platform.name.isBlank() ? "" : this.platform.name;
        }
    }

    /**
     * 把按钮绑到一个站台。与 PSL 的 {@code PslBlockEntity#bindPlatform} 同一套：
     * 先 {@code getClosePlatformId(..., 8, 6, 6)}，再退回 {@code getPlatformByPos}。
     *
     * @return 找不到站台时返回 {@code null}（调用方据此「一辆车都不停」）
     */
    @Nullable
    public static Resolved resolve(final ServerWorld world, final BlockPos pos) {
        final RailwayData data;
        try {
            data = RailwayData.getInstance(world);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] esb: RailwayData unavailable", t);
            return null;
        }
        if (data == null || data.platforms == null) {
            return null;
        }
        final DataCache cache = data.dataCache;

        // ① 与 PSL 一致的近距离查找。
        long found = 0L;
        try {
            found = RailwayData.getClosePlatformId(data.platforms, cache, pos,
                    CLOSE_RADIUS, CLOSE_VERTICAL, CLOSE_HORIZONTAL);
        } catch (final Throwable ignored) {
            found = 0L;
        }
        // ② 退回「坐标正好是站台方块」的精确匹配。
        if (found == 0L) {
            try {
                final Platform exact = RailwayData.getPlatformByPos(data.platforms, pos);
                if (exact != null) {
                    found = exact.id;
                }
            } catch (final Throwable ignored) {
                found = 0L;
            }
        }
        if (found == 0L) {
            return null;
        }

        final Platform platform = findPlatform(data, found);
        if (platform == null) {
            return null;
        }

        final Set<Long> platformIds = new LinkedHashSet<>();
        platformIds.add(Long.valueOf(platform.id));
        final Set<UUID> platformRails = platformRails(data, platformIds);
        if (platformRails.isEmpty()) {
            // 站台轨道拿不到时仍旧认主判据（savedRailBaseId == platformId）。
        }
        return new Resolved(ownerStation(data, cache, platform), platform, platformIds, platformRails);
    }

    @Nullable
    private static Platform findPlatform(final RailwayData data, final long platformId) {
        if (data.platforms == null) {
            return null;
        }
        for (final Platform platform : data.platforms) {
            if (platform != null && platform.id == platformId) {
                return platform;
            }
        }
        return null;
    }

    /** 站台 → 所属车站：先查 MTR 的 {@code platformIdToStation}，再按坐标兜底。拿不到就 null。 */
    @Nullable
    private static Station ownerStation(final RailwayData data, @Nullable final DataCache cache,
                                        final Platform platform) {
        try {
            if (cache != null && cache.platformIdToStation != null) {
                final Station owner = cache.platformIdToStation.get(Long.valueOf(platform.id));
                if (owner != null) {
                    return owner;
                }
            }
        } catch (final Throwable ignored) {
            // 落到下面的几何兜底。
        }
        try {
            if (data.stations == null) {
                return null;
            }
            final BlockPos mid = platform.getMidPos();
            if (mid == null) {
                return null;
            }
            for (final Station station : data.stations) {
                if (station != null && AreaBase.nonNullCorners(station)
                        && station.inArea(mid.getX(), mid.getZ())) {
                    return station;
                }
            }
        } catch (final Throwable ignored) {
            // 拿不到站名也不影响扣车。
        }
        return null;
    }

    /** 站台 id 集合 → 这些站台的轨道身份（{@link PathData#getRailProduct()} 可比的那套 UUID）。 */
    private static Set<UUID> platformRails(final RailwayData data, final Set<Long> platformIds) {
        final Set<UUID> rails = new HashSet<>();
        if (platformIds.isEmpty() || data.platforms == null) {
            return rails;
        }
        for (final Platform platform : data.platforms) {
            if (platform == null || !platformIds.contains(Long.valueOf(platform.id))) {
                continue;
            }
            // getOrderedPositions 给的是沿站台轴线的端点序列；相邻两点之间那段就是站台轨道。
            final List<BlockPos> positions;
            try {
                positions = platform.getOrderedPositions(platform.getMidPos(), true);
            } catch (final Throwable t) {
                continue;
            }
            if (positions == null || positions.size() < 2) {
                continue;
            }
            for (int i = 0; i + 1 < positions.size(); i++) {
                final BlockPos a = positions.get(i);
                final BlockPos b = positions.get(i + 1);
                if (a != null && b != null && !a.equals(b)) {
                    rails.add(PathData.getRailProduct(a, b));
                }
            }
        }
        return rails;
    }

    /**
     * 这一段 path 是否踩在本站台上。
     *
     * @param segment       列车 path 里的一段
     * @param platformIds   本站台的 {@code Platform#id} 集合
     * @param platformRails 本站台轨道身份集合
     */
    public static boolean onPlatform(final PathData segment, final Set<Long> platformIds,
                                     final Set<UUID> platformRails) {
        if (segment == null) {
            return false;
        }
        if (platformIds.contains(Long.valueOf(segment.savedRailBaseId))) {
            return true;
        }
        if (platformRails.isEmpty()) {
            return false;
        }
        try {
            final UUID product = segment.getRailProduct();
            return product != null && platformRails.contains(product);
        } catch (final Throwable t) {
            return false;
        }
    }

    /** 站台位置（调试 / 日志 / 按钮扫描的高度范围用）。 */
    public static List<BlockPos> platformPositions(final RailwayData data, final Set<Long> platformIds) {
        final List<BlockPos> positions = new ArrayList<>();
        if (data == null || data.platforms == null) {
            return positions;
        }
        for (final Platform platform : data.platforms) {
            if (platform != null && platformIds.contains(Long.valueOf(platform.id))) {
                final BlockPos mid = platform.getMidPos();
                if (mid != null) {
                    positions.add(mid);
                }
            }
        }
        return positions;
    }
}
