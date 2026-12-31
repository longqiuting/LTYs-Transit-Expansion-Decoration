// 深圳屏蔽门面板的数据装配：从 MTR 的 ClientData 取站序 / 线路色 / 换乘，交给 sz 的绘制器。
//
// 这一层是深圳专用的（方案 A：结构隔离）。它<b>只读</b> MTR 的公开数据
// （ClientData.DATA_CACHE / ClientData.ROUTES），不经过 MTR 的路线图纹理管线、
// 也不经过厦门那套 XiamenRouteStrip 的品牌判断 —— 因此深圳的画法不可能被厦门影响。
package dev.js.mtrheadlight.xiamen.sz;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.xiamen.XiamenRouteStyle;
import dev.js.mtrheadlight.xiamen.XiamenStripPainter;
import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.data.Route;

/**
 * 一块深圳吊板 / 玻璃要画的东西：站序、当前站、线路色、换乘标，外加「门上方」那块
 * 方向面板要用的本站 / 上一站 / 下一站。
 *
 * <p>数据来源与 MTR 自己的线路图完全同一份（{@code requestPlatformIdToRoutes}），
 * 所以站序、当前站、换乘站的判据不会和色带 / 站名对不上。</p>
 */
final class ShenzhenRouteData {

    /** 线路图要的站名（中 / 英），{@code null} 表示这条线画不了线路图。 */
    final String[] names;
    final String[] namesEn;
    final int currentIndex;
    final int lineRgb;
    final XiamenStripPainter.Interchange[] interchanges;

    /** 「往 XX 方向」段：终点站（MTR 的 destination = 线路最后一站）+ 线路号。 */
    final String terminalCjk;
    final String terminalEn;
    final String lineNumber;
    final String routeName;

    /** 门上方面板：本站（可能多线共站，用 ／ 连起来）。 */
    final String currentCjk;
    final String currentEn;
    /** 上一站（灰）/ 下一站（黑）—— 取主线路的相邻站。 */
    final String prevCjk;
    final String prevEn;
    final String nextCjk;
    final String nextEn;

    private ShenzhenRouteData(final String[] names, final String[] namesEn, final int currentIndex,
                              final int lineRgb, final XiamenStripPainter.Interchange[] interchanges,
                              final String terminalCjk, final String terminalEn, final String lineNumber, final String routeName,
                              final String currentCjk, final String currentEn,
                              final String prevCjk, final String prevEn,
                              final String nextCjk, final String nextEn) {
        this.names = names;
        this.namesEn = namesEn;
        this.currentIndex = currentIndex;
        this.lineRgb = lineRgb;
        this.interchanges = interchanges;
        this.terminalCjk = terminalCjk;
        this.terminalEn = terminalEn;
        this.lineNumber = lineNumber;
        this.routeName = routeName;
        this.currentCjk = currentCjk;
        this.currentEn = currentEn;
        this.prevCjk = prevCjk;
        this.prevEn = prevEn;
        this.nextCjk = nextCjk;
        this.nextEn = nextEn;
    }

    /** 够不够画一条线路（至少两站）。 */
    boolean hasRoute() {
        return names != null && names.length >= 2;
    }

    /**
     * 读这个站台的数据。<b>拿不到就返回 {@code null}</b> —— 调用方随即什么都不画
     * （下一帧数据到了自然就画出来，不会留下永久的空白）。
     */
    static ShenzhenRouteData fromLine(dev.js.mtrheadlight.xiamen.FuzhouService.Line line){
        var names=line.stops().stream().map(XiamenStripPainter::cjkPart).toArray(String[]::new);
        var english=line.stops().stream().map(XiamenStripPainter::enPart).toArray(String[]::new);
        var swaps=line.changes().stream().map(t->XiamenStripPainter.Interchange.ofLine(t.index(),t.rgb(),
                XiamenRouteStyle.lineNumber(null,t.name()),t.name())).toArray(XiamenStripPainter.Interchange[]::new);
        int last=names.length-1, i=line.current();
        return new ShenzhenRouteData(names,english,i,line.rgb(),swaps,names[last],english[last],
                XiamenRouteStyle.lineNumber(null,line.name()),line.name(),names[i],english[i],
                i==0?"":names[i-1],i==0?"":english[i-1],i==last?"":names[i+1],i==last?"":english[i+1]);
    }
    static ShenzhenRouteData load(final long platformId) {
        if (platformId == 0L) {
            return null;
        }
        final DecorConfig cfg = DecorConfig.get();
        if (cfg == null || !cfg.xiamenRouteStrip) {
            return null;
        }
        final List<ClientCache.PlatformRouteDetails> all =
                ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
        if (all == null || all.isEmpty()) {
            return null;
        }
        final ClientCache.PlatformRouteDetails primary = primaryDetails(all);
        if (primary == null) {
            return null;
        }
        final List<ClientCache.PlatformRouteDetails.StationDetails> stations = primary.stationDetails;
        if (stations == null || stations.size() < 2) {
            return null;
        }
        final int count = stations.size();
        final String[] names = new String[count];
        final String[] namesEn = new String[count];
        for (int i = 0; i < count; i++) {
            final ClientCache.PlatformRouteDetails.StationDetails station = stations.get(i);
            final String raw = station == null || station.stationName == null ? "" : station.stationName;
            names[i] = XiamenStripPainter.cjkPart(raw);
            namesEn[i] = XiamenStripPainter.enPart(raw);
        }
        final Route route = XiamenRouteStyle.findRoute(platformId, primary.routeName);
        final int lineRgb = route == null && (primary.routeColor & 0xffffff) != 0
                && XiamenRouteStyle.overrideColor(cfg, null, primary.routeName) == null
                ? primary.routeColor & 0xffffff : XiamenRouteStyle.lineColor(cfg, route, primary.routeName);
        // A platform snapshot may omit the second language. Only use the matching terminal of this route.
        if (namesEn[count - 1].isEmpty() && route != null && route.platformIds != null
                && route.platformIds.size() == count) {
            final var last = ClientData.DATA_CACHE.platformIdToStation.get(route.platformIds.get(count - 1).platformId);
            if (last != null && names[count - 1].equals(XiamenStripPainter.cjkPart(last.name))) {
                namesEn[count - 1] = XiamenStripPainter.enPart(last.name);
            }
        }
        final XiamenStripPainter.Interchange[] swaps =
                interchanges(cfg, all, stations, primary.routeName, route);

        // ---- 门上方面板：本站取所有线路（多线共站时用 ／ 连），上下站取主线路的相邻站。
        final StringBuilder cjk = new StringBuilder();
        final StringBuilder en = new StringBuilder();
        for (final ClientCache.PlatformRouteDetails details : all) {
            if (details == null || details.stationDetails == null || details.stationDetails.isEmpty()) {
                continue;
            }
            final int index = clamp(details.currentStationIndex, details.stationDetails.size());
            final ClientCache.PlatformRouteDetails.StationDetails station = details.stationDetails.get(index);
            final String raw = station == null || station.stationName == null ? "" : station.stationName;
            final String one = XiamenStripPainter.cjkPart(raw);
            final String oneEn = XiamenStripPainter.enPart(raw);
            if (!one.isEmpty() && cjk.indexOf(one) < 0) {
                if (cjk.length() > 0) {
                    cjk.append('／');
                }
                cjk.append(one);
            }
            if (!oneEn.isEmpty() && en.indexOf(oneEn) < 0) {
                if (en.length() > 0) {
                    en.append(" / ");
                }
                en.append(oneEn);
            }
        }

        final int index = clamp(primary.currentStationIndex, count);
        String prevCjk = "";
        String prevEn = "";
        String nextCjk = "";
        String nextEn = "";
        if (index - 1 >= 0) {
            final ClientCache.PlatformRouteDetails.StationDetails station = stations.get(index - 1);
            final String raw = station == null || station.stationName == null ? "" : station.stationName;
            prevCjk = XiamenStripPainter.cjkPart(raw);
            prevEn = XiamenStripPainter.enPart(raw);
        }
        if (index + 1 < count) {
            final ClientCache.PlatformRouteDetails.StationDetails station = stations.get(index + 1);
            final String raw = station == null || station.stationName == null ? "" : station.stationName;
            nextCjk = XiamenStripPainter.cjkPart(raw);
            nextEn = XiamenStripPainter.enPart(raw);
        }

        return new ShenzhenRouteData(names, namesEn, primary.currentStationIndex, lineRgb, swaps,
                names[count - 1], namesEn[count - 1],
                XiamenRouteStyle.lineNumber(route, primary.routeName), primary.routeName,
                cjk.toString(), en.toString(), prevCjk, prevEn, nextCjk, nextEn);
    }

    /** 兼容全角编号以及双竖线后的英文 Line N，避免把内部备注里的数字当线路号。 */
    String directionNumber() {
        if (!lineNumber.isEmpty()) return lineNumber;
        if (routeName == null) return "";
        String name = java.text.Normalizer.normalize(routeName, java.text.Normalizer.Form.NFKC);
        String digits = XiamenRouteStyle.lineNumber(null, name);
        if (!digits.isEmpty()) return digits;
        var match = ENGLISH_LINE.matcher(name);
        return match.find() ? match.group(1) : "";
    }

    private static final java.util.regex.Pattern ENGLISH_LINE =
            java.util.regex.Pattern.compile("(?i)\\bLine\\s*([0-9]+)\\b");

    private static int clamp(final int index, final int size) {
        return Math.max(0, Math.min(size - 1, index));
    }

    /**
     * 主线路：多线共站取第一条，跳过环线（环线在 MTR 里画成一圈胶囊，条带画不下）。
     */
    private static ClientCache.PlatformRouteDetails primaryDetails(
            final List<ClientCache.PlatformRouteDetails> all) {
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
     * 线上的换乘站（没有就 {@code null}）。判据与 MTR 画换乘环的那份一致：
     * {@code route.platformIds[i] → platformIdToStation → stationIdToRoutes}，
     * 再用「本站台所有线路的颜色 / 名称」排除自己。
     */
    private static XiamenStripPainter.Interchange[] interchanges(
            final DecorConfig cfg,
            final List<ClientCache.PlatformRouteDetails> allDetails,
            final List<ClientCache.PlatformRouteDetails.StationDetails> stations,
            final String routeName,
            final Route route) {
        final Set<Integer> ownColors = new HashSet<>();
        final Set<String> ownNames = new HashSet<>();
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

        final List<XiamenStripPainter.Interchange> found = new ArrayList<>();
        for (int i = 0; i < stations.size(); i++) {
            final ClientCache.PlatformRouteDetails.StationDetails station = stations.get(i);
            List<ClientCache.ColorNameTuple> tuples = stationInterchangeTuples(route, i,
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
                // 中英同串也拆得开（单轨线 monorail line）；线路号只保留纯数字，
                // 非数字（K3 / 整串名）走无编号两行版式，不会被当成大号数字画成长条。
                found.add(XiamenStripPainter.Interchange.ofLine(i, rgb,
                        XiamenRouteStyle.lineNumber(swapRoute, tuple.name), tuple.name));
            }
        }
        return found.isEmpty() ? null : found.toArray(new XiamenStripPainter.Interchange[0]);
    }

    private static List<ClientCache.ColorNameTuple> stationInterchangeTuples(
            final Route route, final int index, final String expectedStationName,
            final Set<Integer> ownColors, final Set<String> ownNames) {
        if (route == null || route.platformIds == null || index < 0 || index >= route.platformIds.size()) {
            return Collections.emptyList();
        }
        final long platformId = route.platformIds.get(index).platformId;
        final mtr.data.Station station =
                ClientData.DATA_CACHE.platformIdToStation.get(Long.valueOf(platformId));
        if (station == null) {
            return Collections.emptyList();
        }
        if (expectedStationName != null && !expectedStationName.isEmpty()
                && !XiamenStripPainter.cjkPart(expectedStationName)
                .equals(XiamenStripPainter.cjkPart(station.name))) {
            return Collections.emptyList();
        }
        final Map<Integer, ClientCache.ColorNameTuple> all =
                ClientData.DATA_CACHE.stationIdToRoutes.get(Long.valueOf(station.id));
        return all == null ? Collections.<ClientCache.ColorNameTuple>emptyList()
                : foreignTuples(all.values(), ownColors, ownNames);
    }

    private static List<ClientCache.ColorNameTuple> foreignTuples(
            final Collection<ClientCache.ColorNameTuple> tuples,
            final Set<Integer> ownColors, final Set<String> ownNames) {
        if (tuples == null || tuples.isEmpty()) {
            return Collections.emptyList();
        }
        final List<ClientCache.ColorNameTuple> found = new ArrayList<>();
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
}
