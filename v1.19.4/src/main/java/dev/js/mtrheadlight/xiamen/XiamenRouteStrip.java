// 线路条带的 MTR 胶水层：从 MTR 数据取出站序 / 线路色，交给 XiamenStripPainter 画，再转成 NativeImage。
package dev.js.mtrheadlight.xiamen;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Set;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.decor.DecorConfig;
import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.data.Route;
import net.minecraft.client.texture.NativeImage;

/**
 * 吊板（{@code BlockPSDTop}）与半高 APG 玻璃（{@code BlockAPGGlass}）上那条线路图的<b>重绘</b>：
 * 只负责“拿数据 + 换位图”，版式全部在 {@link XiamenStripPainter}（纯 AWT，可离线预览）。
 *
 * <p>1.19.4 首批实现：只保留厦门线路（不含深圳独立画法）。线路色 / 站名上下 / 总开关读
 * {@code DecorConfig}（仪表板里可切换）。
 * 作用域闸门仍是 {@link XiamenRouteScope#active()}：只有本模组自己的渲染器压栈时才接管，
 * MTR 原版屏蔽门一律走它自己那张图。
 *
 * <h2>数据来源（全是 MTR 的公开 API）</h2>
 * <ul>
 *   <li>站台 → 线路：{@code ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId)} →</li>
 *   <li>换乘站：{@code route.platformIds[i] → DATA_CACHE.platformIdToStation → stationIdToRoutes}；</li>
 *   <li>线路对象：{@code ClientData.ROUTES} 里 {@code containsPlatformId(platformId)} 且短名相同的那一条。</li>
 * </ul>
 */
public final class XiamenRouteStrip {

    private XiamenRouteStrip() {
    }

    /**
     * 画一张条带。<b>返回 null 表示“这段我不画”</b>（调用方随即让 MTR 画它自己那张）。
     *
     * @param platformId       面板所属站台（{@code TileEntityRouteBase#getPlatformId}）
     * @param vertical         {@code true} = 竖向线路图（高杆牌那种），本类不接管
     * @param flip             {@code true} = 行进方向朝左（MTR 的 {@code arrowDirection == 2}）
     * @param aspectRatio      面板的 宽/高（MTR 用它定图片尺寸）
     * @param transparentWhite MTR 的 {@code transparentWhite}：吊板 = {@code true}（透明底），
     *                         半高玻璃 = {@code false}（白底）
     */
    public static NativeImage paint(final long platformId, final boolean vertical, final boolean flip,
                                    final float aspectRatio, final boolean transparentWhite) {
        try {
            // ★ 作用域闸门：只有“正在渲染本模组的吊板 / 玻璃”时才接管。
            if (!XiamenRouteScope.active()) {
                return null;
            }
            final DecorConfig cfg = DecorConfig.get();
            if (cfg == null || !cfg.xiamenRouteStrip) {
                return null;
            }
            if (vertical || !(aspectRatio > 0.05f)) {
                return null;
            }
            final List<ClientCache.PlatformRouteDetails> all =
                    ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
            final ClientCache.PlatformRouteDetails details = primaryDetails(all);
            if (details == null) {
                return null;
            }
            final List<ClientCache.PlatformRouteDetails.StationDetails> stations = details.stationDetails;
            final int count = stations == null ? 0 : stations.size();
            if (count < 2) {
                return null;
            }
            final Route route = XiamenRouteStyle.findRoute(platformId, details.routeName);
            final int lineRgb = XiamenRouteStyle.lineColor(cfg, route, details.routeName);

            final XiamenStripPainter.Model model = new XiamenStripPainter.Model();
            model.names = new String[count];
            model.namesEn = new String[count];
            for (int i = 0; i < count; i++) {
                final ClientCache.PlatformRouteDetails.StationDetails station = stations.get(i);
                final String raw = station == null ? "" : station.stationName;
                model.names[i] = XiamenStripPainter.cjkPart(raw);
                model.namesEn[i] = XiamenStripPainter.enPart(raw);
            }
            model.currentIndex = details.currentStationIndex;
            model.lineRgb = lineRgb;
            model.lineNumber = XiamenRouteStyle.lineNumber(route, details.routeName);
            // 镜像由「这一格方块上的 ARROW_DIRECTION」决定（0 = 不镜像，1/2/3 = 镜像）。
            final int direction = XiamenRouteScope.arrowDirection();
            model.direction = direction != 0 ? direction : (flip ? 2 : 0);
            model.namesBelow = cfg.routeStripNamesBelow;
            model.aspectRatio = aspectRatio;
            model.transparent = transparentWhite;
            model.interchanges = interchanges(cfg, all, stations, details.routeName, route);

            final BufferedImage image = XiamenStripPainter.paint(model);
            if (image == null) {
                return null;
            }
            return toNativeImage(image);
        } catch (Throwable t) {
            // 任何异常都不许影响渲染：直接让 MTR 画原来那张。
            LteLog.LOGGER.warn("[lte] route strip: fell back to MTR's route map", t);
            return null;
        }
    }

    /**
     * 这个站台的主线路。多线共站时取<b>第一条</b>，跳过环线（环线在 MTR 里画的是一圈胶囊，
     * 条带画不下）。
     */
    private static ClientCache.PlatformRouteDetails primaryDetails(
            final List<ClientCache.PlatformRouteDetails> all) {
        if (all == null || all.isEmpty()) {
            return null;
        }
        for (final ClientCache.PlatformRouteDetails details : all) {
            if (details == null) {
                continue;
            }
            if (details.circularState != Route.CircularState.NONE) {
                continue;
            }
            if (details.stationDetails != null && details.stationDetails.size() >= 2) {
                return details;
            }
        }
        return null;
    }

    /**
     * 线上的换乘站（没有就 null）。判据与 MTR 画换乘环的那份一致：
     * {@code route.platformIds[i] → platformIdToStation → stationIdToRoutes}，
     * 再用「本站台所有线路的颜色 / 名称」排除自己。
     */
    private static XiamenStripPainter.Interchange[] interchanges(
            final DecorConfig cfg,
            final List<ClientCache.PlatformRouteDetails> allDetails,
            final List<ClientCache.PlatformRouteDetails.StationDetails> stations,
            final String routeName,
            final Route route) {
        final Set<Integer> ownColors = new java.util.HashSet<>();
        final Set<String> ownNames = new java.util.HashSet<>();
        if (allDetails != null) {
            for (final ClientCache.PlatformRouteDetails details : allDetails) {
                if (details == null) {
                    continue;
                }
                ownColors.add(Integer.valueOf(details.routeColor & 0xFFFFFF));
                ownNames.add(XiamenRouteStyle.shortName(details.routeName));
            }
        }
        ownColors.add(Integer.valueOf(XiamenRouteStyle.lineColor(cfg, route, routeName) & 0xFFFFFF));
        ownNames.add(XiamenRouteStyle.shortName(routeName));

        final java.util.List<XiamenStripPainter.Interchange> found = new java.util.ArrayList<>();
        for (int i = 0; i < stations.size(); i++) {
            final ClientCache.PlatformRouteDetails.StationDetails station = stations.get(i);
            java.util.List<ClientCache.ColorNameTuple> tuples = stationInterchangeTuples(route, i,
                    station == null ? null : station.stationName, ownColors, ownNames);
            if (tuples.isEmpty() && station != null) {
                tuples = foreignTuples(station.interchangeRoutes, ownColors, ownNames);
            }
            for (final ClientCache.ColorNameTuple tuple : tuples) {
                final Route swapRoute = XiamenRouteStyle.findRouteByName(tuple.name);
                final Integer override = XiamenRouteStyle.overrideColor(cfg, swapRoute, tuple.name);
                final int rgb;
                if (override != null) {
                    rgb = override.intValue();
                } else if ((tuple.color & 0xFFFFFF) != 0) {
                    rgb = tuple.color & 0xFFFFFF;
                } else {
                    rgb = XiamenRouteStyle.lineColor(cfg, swapRoute, tuple.name);
                }
                found.add(XiamenStripPainter.Interchange.ofLine(i, rgb,
                        XiamenRouteStyle.lineNumber(swapRoute, tuple.name), tuple.name));
            }
        }
        return found.isEmpty() ? null : found.toArray(new XiamenStripPainter.Interchange[0]);
    }

    /** 第 {@code index} 站所属车站上全部“别的线路”（按线路色升序，确定性）。 */
    private static java.util.List<ClientCache.ColorNameTuple> stationInterchangeTuples(
            final Route route, final int index, final String expectedStationName,
            final Set<Integer> ownColors, final Set<String> ownNames) {
        if (route == null || route.platformIds == null || index < 0 || index >= route.platformIds.size()) {
            return java.util.Collections.emptyList();
        }
        final long platformId = route.platformIds.get(index).platformId;
        final mtr.data.Station station =
                ClientData.DATA_CACHE.platformIdToStation.get(Long.valueOf(platformId));
        if (station == null) {
            return java.util.Collections.emptyList();
        }
        if (expectedStationName != null && !expectedStationName.isEmpty()
                && !XiamenStripPainter.cjkPart(expectedStationName)
                .equals(XiamenStripPainter.cjkPart(station.name))) {
            return java.util.Collections.emptyList();
        }
        final java.util.Map<Integer, ClientCache.ColorNameTuple> all =
                ClientData.DATA_CACHE.stationIdToRoutes.get(Long.valueOf(station.id));
        return all == null ? java.util.Collections.<ClientCache.ColorNameTuple>emptyList()
                : foreignTuples(all.values(), ownColors, ownNames);
    }

    /** 挑出全部“不是本站台自己的线路”（颜色和名称都要排除），按线路色升序。 */
    private static java.util.List<ClientCache.ColorNameTuple> foreignTuples(
            final java.util.Collection<ClientCache.ColorNameTuple> tuples,
            final Set<Integer> ownColors, final Set<String> ownNames) {
        if (tuples == null || tuples.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        final java.util.List<ClientCache.ColorNameTuple> found = new java.util.ArrayList<>();
        for (final ClientCache.ColorNameTuple tuple : tuples) {
            if (tuple == null || tuple.name == null || tuple.name.isEmpty()) {
                continue;
            }
            if (ownColors.contains(Integer.valueOf(tuple.color & 0xFFFFFF))
                    || ownNames.contains(XiamenRouteStyle.shortName(tuple.name))) {
                continue;
            }
            boolean dup = false;
            for (final ClientCache.ColorNameTuple kept : found) {
                if ((kept.color & 0xFFFFFF) == (tuple.color & 0xFFFFFF)
                        && XiamenRouteStyle.shortName(kept.name)
                        .equals(XiamenRouteStyle.shortName(tuple.name))) {
                    dup = true;
                    break;
                }
            }
            if (!dup) {
                found.add(tuple);
            }
        }
        found.sort((a, b) -> Integer.compare(a.color & 0xFFFFFF, b.color & 0xFFFFFF));
        return found;
    }

    /**
     * 吊板 / 玻璃上那块“方向面板”的替代品：写当前站名（中英文两行、水平居中），不画方向小箭头。
     *
     * <p>返回 {@code null}（不是我们的方块 / 没有线路数据 / 任何异常）表示“这块不接管”。
     */
    public static NativeImage directionArrow(final long platformId, final boolean hasLeft, final boolean hasRight,
                                             final boolean showToString, final float aspectRatio) {
        try {
            if (!XiamenRouteScope.active()) {
                return null;
            }
            final DecorConfig cfg = DecorConfig.get();
            if (cfg == null || !cfg.xiamenRouteStrip) {
                return null;
            }
            if (!(aspectRatio > 0.05f)) {
                return null;
            }
            final List<ClientCache.PlatformRouteDetails> all =
                    ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
            if (all == null || all.isEmpty()) {
                return null;
            }
            final StringBuilder cjk = new StringBuilder();
            final StringBuilder en = new StringBuilder();
            for (final ClientCache.PlatformRouteDetails details : all) {
                if (details == null || details.stationDetails == null || details.stationDetails.isEmpty()) {
                    continue;
                }
                final int index = Math.max(0, Math.min(details.stationDetails.size() - 1,
                        details.currentStationIndex));
                final ClientCache.PlatformRouteDetails.StationDetails station = details.stationDetails.get(index);
                final String rawName = station == null ? "" : station.stationName;
                if (rawName == null || rawName.trim().isEmpty()) {
                    continue;
                }
                final String cjkName = XiamenStripPainter.cjkPart(rawName);
                final String enName = XiamenStripPainter.enPart(rawName);
                if (!cjkName.isEmpty() && cjk.indexOf(cjkName) < 0) {
                    if (cjk.length() > 0) {
                        cjk.append('／');
                    }
                    cjk.append(cjkName);
                }
                if (!enName.isEmpty() && en.indexOf(enName) < 0) {
                    if (en.length() > 0) {
                        en.append(" / ");
                    }
                    en.append(enName);
                }
            }
            if (cjk.length() == 0 && en.length() == 0) {
                return null;
            }
            final BufferedImage image = XiamenDirectionPanel.paint(
                    cjk.toString(), en.toString(), aspectRatio, hasLeft, hasRight);
            if (image == null) {
                return null;
            }
            return toNativeImage(image);
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] direction panel: fell back to MTR's direction arrow", t);
            return null;
        }
    }

    /**
     * <b>本站站名板</b>：门洞正上方那一格的站名段。
     *
     * <p>与 MTR 3.6（1.20.1）的 {@code RouteMapGenerator#generateStationName} 观感一致：
     * 画布高 {@link XiamenDirectionPanel#IMG_HEIGHT}、宽 = 高 × 面板宽高比，<b>背景不铺</b>
     * （{@code transparent} 时才全透明），黑字居中，中文大字在上、英文小字在下。
     * 旧版 MTR 3.2.2 只有 {@code generateSingleRowStationName}（白底 + 单行、字偏在一边），
     * 所以吊板站名段不能再用 MTR 那张图。</p>
     *
     * @param platformId  面板所属站台（{@code TileEntityRouteBase#getPlatformId}）
     * @param aspectRatio 面板 宽/高
     * @param transparent {@code true} = 透明底（吊板，白板来自方块模型）；{@code false} = 白底（半高玻璃）
     * @return {@code null} = 这一帧不画（拿不到站名 / 宽高比非法 / 任何异常）
     */
    public static NativeImage stationPlate(final long platformId, final float aspectRatio,
                                            final boolean transparent) {
        try {
            if (!(aspectRatio > 0.05f)) {
                return null;
            }
            final String raw = stationNameOf(platformId);
            if (raw == null || raw.trim().isEmpty()) {
                return null;
            }
            final BufferedImage image = XiamenDirectionPanel.stationPlate(
                    XiamenStripPainter.cjkPart(raw), XiamenStripPainter.enPart(raw), aspectRatio, transparent);
            return image == null ? null : toNativeImage(image);
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] station plate: skipped this frame", t);
            return null;
        }
    }

    /**
     * 站台所属车站的名字（MTR 的存储格式 {@code 中文|English}）。
     *
     * <p>MTR 3.2.2 的 {@code RouteMapGenerator#getStationName(long)} 是 <b>private</b>
     * （{@code javap -p} 核对过，2026-12-06），所以走同一个来源的公开入口：
     * 先 {@code ClientData.DATA_CACHE.platformIdToStation}（站台 → 车站，直接、不依赖线路数据是否下发），
     * 再退回线路数据里的「当前站」站名（与「往 XX 方向」段同一来源）。</p>
     */
    private static String stationNameOf(final long platformId) {
        try {
            final mtr.data.Station station =
                    ClientData.DATA_CACHE.platformIdToStation.get(Long.valueOf(platformId));
            if (station != null && station.name != null && !station.name.trim().isEmpty()) {
                return station.name;
            }
        } catch (Throwable ignored) {
            // 映射表还没建好：走下面的兜底。
        }
        try {
            final List<ClientCache.PlatformRouteDetails> all =
                    ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
            if (all != null) {
                for (final ClientCache.PlatformRouteDetails details : all) {
                    if (details == null || details.stationDetails == null
                            || details.stationDetails.isEmpty()) {
                        continue;
                    }
                    final int index = Math.max(0, Math.min(details.stationDetails.size() - 1,
                            details.currentStationIndex));
                    final ClientCache.PlatformRouteDetails.StationDetails station =
                            details.stationDetails.get(index);
                    final String name = station == null ? null : station.stationName;
                    if (name != null && !name.trim().isEmpty()) {
                        return name;
                    }
                }
            }
        } catch (Throwable ignored) {
            // 没有线路数据：这一帧不画站名。
        }
        return null;
    }

    /** ARGB → {@code NativeImage#setColor} 要的 ABGR 字节序。 */
    private static int abgr(final int argb) {
        return (argb & 0xFF00FF00)
                | ((argb & 0x00FF0000) >>> 16)
                | ((argb & 0x000000FF) << 16);
    }

    /**
     * {@link BufferedImage} → {@link NativeImage}（RGBA）。
     *
     * <p>alpha 保留，最后按 “&lt; 64 丢弃、其余不透明” 量化 —— 面板走 cutout 渲染层，
     * 半透明边缘会被当成实心像素，量化后文字边缘才干净。
     */
    private static NativeImage toNativeImage(final BufferedImage image) {
        final int w = image.getWidth();
        final int h = image.getHeight();
        final int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        final NativeImage nativeImage = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            final int row = y * w;
            for (int x = 0; x < w; x++) {
                final int color = argb[row + x];
                final int a = (color >>> 24) & 0xFF;
                final int quantized = a < 64 ? 0 : 0xFF000000 | (color & 0xFFFFFF);
                nativeImage.setColor(x, y, abgr(quantized));
            }
        }
        return nativeImage;
    }
}
