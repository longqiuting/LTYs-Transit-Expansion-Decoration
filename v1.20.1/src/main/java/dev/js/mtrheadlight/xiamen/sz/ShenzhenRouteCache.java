// 深圳屏蔽门线路图 / 门上方车站面板的「独立纹理缓存 + 独立注册表」。
//
// 为什么必须独立（方案 A，结构隔离）：
//   MTR 的 ClientCache 是按 platformId + 面板参数缓存纹理的全局表。同一个站台上既可能摆
//   厦门的门、也可能摆深圳的门，两者的 platformId / 宽高完全一样 —— 只要共用一个缓存键，
//   谁先生成就一直显示谁那张图（这就是「深圳串成厦门」的根因）。旧实现靠 volatile 的
//   “最近一次品牌” 兜底，而线路图是在 ForkJoinPool 线程上画的，两个品牌交错渲染时必然串。
//
//   这里改成天津地铁那套结构隔离：深圳自己一套 Identifier（mtrlte:dynamic/sz_*），
//   自己生成、自己注册 TextureManager、自己清缓存。纹理键里带 站台 + 部件 + 方向 + 宽高比，
//   完全不经过 MTR 的 route_map_* 键，也不经过厦门那套 XiamenRouteStrip 的品牌判断 ——
//   厦门和深圳的图在数据结构上就不可能互相覆盖。
//
// 线程约定：registerTexture 只能在客户端主线程（渲染线程）调用，所以本类所有入口
// 都要求在主线程执行；不满足时返回 null（调用方这一帧不画，下一帧再画）。
package dev.js.mtrheadlight.xiamen.sz;

import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.xiamen.ShenzhenDirectionArrow;
import dev.js.mtrheadlight.xiamen.ShenzhenDirectionPanel;
import dev.js.mtrheadlight.xiamen.ShenzhenRouteMap;
import dev.js.mtrheadlight.xiamen.XiamenDirectionArrow;
import dev.js.mtrheadlight.xiamen.XiamenDirectionPanel;
import dev.js.mtrheadlight.xiamen.XiamenStripPainter;
import mtr.client.ClientData;
import mtr.data.Station;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.profiler.Profiler;

/**
 * 厦门、深圳线路图 / 面板纹理缓存。<b>一张图 = 一个 Identifier</b>。
 *
 * <h2>缓存键的构成</h2>
 * <pre>
 *   key = 品牌(sz|xm) | 部件(top|glass|direction) | platformId | 方向(0..3) | Float.floatToIntBits(aspectRatio)
 *   id  = mtrlte:dynamic/<品牌>_<部件><方向>_<platformId 的 36 进制>_<宽高比的 16 进制位模式>
 *         例：mtrlte:dynamic/sz_d2_1k_40c00000   /   mtrlte:dynamic/xm_d2_1k_40c00000
 * </pre>
 * <b>品牌进键</b>：同一个站台上厦门门和深圳门的 platformId / 宽高比完全一样，方向段又都用
 * 同一个部件字符 —— 不带品牌的话两款的「往XX方向」会互相顶掉（先画的赢，之后一直显示它）。
 * 品牌放在 key 的第一段、id 的第一节，肉眼可辨，也不会和 MTR 的 route_map_* 撞。
 * 方向取方块上的 {@code ARROW_DIRECTION} 原值（0/1/2/3），直接作为
 * {@code ShenzhenRouteMap.paint} 的 {@code direction} 参数 —— 不在生成之后再镜像。
 *
 * <h2>什么时候清</h2>
 * <ul>
 *   <li>{@link ClientLifecycleEvents#CLIENT_STOPPING}：客户端退出；</li>
 *   <li>{@link ClientPlayConnectionEvents#DISCONNECT}：断线 / 换世界（别把上一张存档的旧图带过去）；</li>
 *   <li>Fabric 资源重载（F3+T / 换资源包）：TextureManager 会把动态贴图一起关掉，
 *       旧 GL id 失效，必须重建；这里连缓存表一起清掉。</li>
 * </ul>
 * 清空只销毁自己注册的贴图，别的模组 / MTR 的贴图一张都不碰。
 */
public final class ShenzhenRouteCache {

    /** 与 {@code fabric.mod.json} 的 mod id 一致。 */
    private static final String NAMESPACE = "mtrlte";

    /** 品牌标记：深圳。进缓存 key 的第一段、纹理 id 的第一节。 */
    private static final String BRAND_SHENZHEN = "sz";

    /** 品牌标记：厦门。 */
    private static final String BRAND_XIAMEN = "xm";

    /** 部件：吊板（写死画门上方车站面板）。 */
    private static final char KIND_TOP = 't';
    /** 部件：半高玻璃（写死画线路图）。 */
    private static final char KIND_GLASS = 'g';
    /** 部件：「往 XX 方向」段（与线路图按位置交替）。 */
    private static final char KIND_DIRECTION = 'd';

    /** 部件：站名板（玻璃正面 / 背面那一张，<b>不需要线路数据</b>，只读本站站名）。 */
    private static final char KIND_NAME = 'n';

    private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();

    private static volatile boolean warned;

    private static boolean eventsRegistered;

    private ShenzhenRouteCache() {
    }

    /** 只画一张位图的东西：给 {@link ShenzhenRouteData} 出图。{@code transparent} = 吊板透明底 / 玻璃白底。 */
    @FunctionalInterface
    private interface Painter {
        BufferedImage paint(ShenzhenRouteData data, int direction, float aspectRatio, boolean transparent);
    }

    /** 一张注册进 TextureManager 的贴图。 */
    private static final class Entry {
        final long created = System.currentTimeMillis();
        final Identifier id;
        final NativeImageBackedTexture texture;

        Entry(final Identifier id, final NativeImageBackedTexture texture) {
            this.id = id;
            this.texture = texture;
        }
    }

    // 对外入口：两个渲染器各调一个，品牌 / 部件由调用点写死，不做运行期判断。

    /**
     * 吊板（全高）上那块「本站 / 上一站 / 下一站」面板。
     *
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 Identifier；{@code null} = 这一帧不画
     */
    public static Identifier stationPanel(final long platformId, final int direction, final float aspectRatio,
                                          final boolean transparent) {
        return get(BRAND_SHENZHEN, KIND_TOP, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> ShenzhenDirectionPanel.paint(
                        data.currentCjk, data.currentEn,
                        data.prevCjk, data.prevEn,
                        data.nextCjk, data.nextEn,
                        data.lineRgb, dir, aspect, clear));
    }

    /**
     * 半高 APG 玻璃上的线路图。
     *
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 Identifier；{@code null} = 这一帧不画
     */
    /** 厦门款「本站站名」段：白底 + 中文大 + 英文小（XiamenDirectionPanel#paint），缓存键带品牌 xm。 */
    public static Identifier xiamenStationPanel(final long platformId, final int direction,
                                                final float aspectRatio, final boolean transparent) {
        return get(BRAND_XIAMEN, KIND_TOP, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> dev.js.mtrheadlight.xiamen.XiamenDirectionPanel.paint(
                        data.currentCjk, data.currentEn, aspect));
    }

    /**
     * 厦门款站名板（<b>不依赖线路数据</b>）：白底 + 中文大 + 英文小，只读本站站名
     * （{@code ClientData.DATA_CACHE.platformIdToStation}）。
     *
     * <p>和 {@link #xiamenStationPanel} 的区别：后者走 {@link ShenzhenRouteData#load}，
     * 要求该站台有 ≥2 站的线路数据、且玩家没关「厦门线路条带」配置；这里只要站台能对应到车站
     * 就一定有图。玻璃正面 / 背面都用这一张，所以它必须够稳。</p>
     *
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 Identifier；{@code null} = 这一帧不画
     */
    public static Identifier xiamenStationName(final long platformId, final float aspectRatio,
                                               final boolean transparent) {
        return get(BRAND_XIAMEN, KIND_NAME, platformId, 0, aspectRatio, transparent, false,
                (data, dir, aspect, clear) -> {
                    final Station station = ClientData.DATA_CACHE.platformIdToStation.get(platformId);
                    if (station == null || station.name == null || station.name.isEmpty()) {
                        return null;
                    }
                    return XiamenDirectionPanel.paint(
                            XiamenStripPainter.cjkPart(station.name),
                            XiamenStripPainter.enPart(station.name), aspect);
                });
    }

    // A missing data snapshot must leave the actual metal exposed while the route loads.
    public static Identifier headerRoute(boolean shenzhen,long platformId,int direction,float aspect) {
        return panelRoute(shenzhen,platformId,direction,aspect,true);
    }

    /** Keep both brands out of the shared MTR async texture key. Fall back while data syncs. */
    public static Identifier panelRoute(boolean shenzhen, long platformId, int direction,
                                        float aspectRatio, boolean transparent) {
        Identifier id = shenzhen ? routeMap(platformId, direction, aspectRatio, transparent)
                : get(BRAND_XIAMEN, KIND_GLASS, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> {
                    return strip(data,dir,aspect,clear);
                });
        return id != null || transparent ? id : ClientData.DATA_CACHE.getRouteMap(platformId, false,
                direction == 2, aspectRatio, transparent).resourceLocation;
    }

    private static BufferedImage strip(ShenzhenRouteData data,int dir,float aspect,boolean clear){
        XiamenStripPainter.Model model = new XiamenStripPainter.Model();
        model.names = data.names;
        model.namesEn = data.namesEn;
        model.currentIndex = data.currentIndex;
        model.lineRgb = data.lineRgb;
        model.lineNumber = data.lineNumber;
        model.interchanges = data.interchanges;
        model.direction = dir;
        model.namesBelow = DecorConfig.get().routeStripNamesBelow;
        model.transparent = clear;
        model.aspectRatio = aspect;
        return XiamenStripPainter.paint(model);
    }

    /** A brush selection is a directed service, even when several lines share a platform. */
    public static Identifier selected(dev.js.mtrheadlight.xiamen.FuzhouService.Line line,boolean sz,boolean direction,
                                      int arrow,float aspect,boolean clear){
        if(line.stops().size()<2 || !DecorConfig.get().xiamenRouteStrip)return null;
        String key="panel/"+line.key()+"_"+sz+"_"+direction+"_"+arrow+"_"+Float.floatToIntBits(aspect)+"_"+clear;
        return dev.js.mtrheadlight.xiamen.FuzhouService.sign(key,()->{
            var data=ShenzhenRouteData.fromLine(line);
            if(direction)return sz?ShenzhenDirectionArrow.paint(data.terminalCjk,data.terminalEn,data.lineRgb,data.directionNumber(),arrow,aspect,clear,data.routeName)
                    :XiamenDirectionArrow.paint(data.terminalCjk,data.terminalEn,data.nextCjk,data.nextEn,data.lineRgb,arrow,aspect,clear);
            return sz?ShenzhenRouteMap.paint(data.names,data.namesEn,data.currentIndex,data.lineRgb,data.interchanges,arrow,aspect,clear)
                    :strip(data,arrow,aspect,clear);
        });
    }

    public static Identifier routeMap(final long platformId, final int direction, final float aspectRatio,
                                      final boolean transparent) {
        return get(BRAND_SHENZHEN, KIND_GLASS, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> ShenzhenRouteMap.paint(
                        data.names, data.namesEn, data.currentIndex,
                        data.lineRgb, data.interchanges, dir, aspect, clear));
    }

    /**
     * 「往 &lt;终点站&gt; 方向」段（与线路图按位置自动交替出现的那一块）。
     *
     * @param direction MTR 的 {@code ARROW_DIRECTION} 原值（0/1/2/3）—— 直接进缓存键，
     *                  四种档位各缓存一张
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 Identifier；{@code null} = 这一帧不画
     */
    public static Identifier directionArrow(final long platformId, final int direction,
                                            final float aspectRatio, final boolean transparent) {
        return get(BRAND_SHENZHEN, KIND_DIRECTION, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> ShenzhenDirectionArrow.paint(
                        data.terminalCjk, data.terminalEn, data.lineRgb, data.directionNumber(),
                        dir, aspect, clear, data.routeName));
    }

    /**
     * 厦门款「往 XX 方向」段（下一站 + 方向，不再交给 MTR 的 {@code RenderType.ARROW}）。
     *
     * <p>数据和深圳同一份（{@link ShenzhenRouteData} 只读 MTR 的 {@code ClientData}，本来就与品牌无关），
     * 但<b>缓存键带品牌 {@code xm}</b>，和深圳那张分开存 —— 同站台同方向也不会互相顶。</p>
     *
     * @param direction MTR 的 {@code ARROW_DIRECTION} 原值（0/1/2/3）
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 Identifier；{@code null} = 这一帧不画
     */
    public static Identifier xiamenDirectionArrow(final long platformId, final int direction,
                                                  final float aspectRatio, final boolean transparent) {
        return get(BRAND_XIAMEN, KIND_DIRECTION, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> XiamenDirectionArrow.paint(
                        data.terminalCjk, data.terminalEn, data.nextCjk, data.nextEn,
                        data.lineRgb, dir, aspect, clear));
    }

    // 缓存主体

    private static Identifier get(final String brand, final char kind, final long platformId,
                                  final int direction, final float aspectRatio, final boolean transparent,
                                  final Painter painter) {
        return get(brand, kind, platformId, direction, aspectRatio, transparent, true, painter);
    }

    /**
     * @param needsRouteData {@code false} = 这一张图不需要线路数据（站名板），
     *                       画家拿到 {@code null} 也能画；{@code true} = 先用
     *                       {@link ShenzhenRouteData#load} 取数据，取不到就不画
     */
    private static Identifier get(final String brand, final char kind, final long platformId,
                                  final int direction, final float aspectRatio, final boolean transparent,
                                  final boolean needsRouteData, final Painter painter) {
        if (platformId == 0L || !(aspectRatio > 0.05f)) {
            return null;
        }
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || !client.isOnThread()) {
            // registerTexture 只能在客户端主线程：别的线程这一帧就先不画。
            return null;
        }
        final int dir = direction & 0x3;
        final int aspectBits = Float.floatToIntBits(aspectRatio);
        final String key = brand + "|" + kind + "|" + (transparent ? "tr" : "op") + "|" + platformId + "|"
                + dir + "|" + Integer.toHexString(aspectBits);

        final Entry existing = ENTRIES.get(key);
        if (existing != null) {
            if (!ClientData.DATA_CACHE.needsRefresh(existing.created) && stillRegistered(client, existing)) {
                return existing.id;
            }
            // 资源重载把动态贴图关了：旧的作废，下面按同一个 id 重新注册。
            ENTRIES.remove(key);
            destroy(client, existing);
        }

        try {
            final ShenzhenRouteData data;
            if (needsRouteData) {
                data = ShenzhenRouteData.load(platformId);
                if (data == null) {
                    return null;
                }
                if (kind != KIND_TOP && !data.hasRoute()) {
                    return null;
                }
            } else {
                data = null;
            }
            final BufferedImage image = painter.paint(data, dir, aspectRatio, transparent);
            if (image == null) {
                return null;
            }
            final Identifier id = idOf(brand, kind, platformId, dir, aspectBits, transparent);
            final NativeImageBackedTexture texture = new NativeImageBackedTexture(toNativeImage(image));
            client.getTextureManager().registerTexture(id, texture);
            ENTRIES.put(key, new Entry(id, texture));
            if (kind == KIND_GLASS) {
                LteLog.LOGGER.info("[lte] route map ready: {} {}x{} stations={}", id,
                        image.getWidth(), image.getHeight(), data.names.length);
            }
            return id;
        } catch (final Throwable t) {
            // 任何异常都只让这一帧留白：绝不影响渲染管线，也不会变成紫黑格。
            if (!warned) {
                warned = true;
                LteLog.LOGGER.warn("[lte] sz route cache: cannot build the panel texture", t);
            }
            return null;
        }
    }

    /**
     * 纹理 id：{@code mtrlte:dynamic/<sz|xm>_<t|g|d><dir>_<platformId base36>_<aspect bits hex>}。
     *
     * <p>Identifier 的 path 只允许小写字母 / 数字 / {@code _ - . /}，所以站台 id 用 36 进制、
     * 宽高比用 {@link Float#floatToIntBits(float)} 的 16 进制（都是合法字符，且不会撞）。
     * 品牌在最前面一节，所以深圳的 {@code sz_d2_…} 和厦门的 {@code xm_d2_…} 是两张不同的图。</p>
     */
    private static Identifier idOf(final String brand, final char kind, final long platformId,
                                   final int direction, final int aspectBits, final boolean transparent) {
        final String path = "dynamic/" + brand + "_" + kind + (transparent ? "t" : "w") + direction
                + "_" + Long.toString(platformId, 36)
                + "_" + Integer.toHexString(aspectBits);
        return new Identifier(NAMESPACE, path);
    }

    private static boolean stillRegistered(final MinecraftClient client, final Entry entry) {
        try {
            return client.getTextureManager().getTexture(entry.id) == entry.texture;
        } catch (final Throwable ignored) {
            return false;
        }
    }

    /**
     * 清空所有本类注册的贴图。<b>只</b>销毁自己注册的那些 —— MTR 的和别的模组的一律不动。
     */
    public static void clear() {
        dev.js.mtrheadlight.xiamen.FuzhouService.clear();
        final MinecraftClient client = MinecraftClient.getInstance();
        for (final Entry entry : ENTRIES.values()) {
            destroy(client, entry);
        }
        ENTRIES.clear();
    }

    private static void destroy(final MinecraftClient client, final Entry entry) {
        try {
            if (client != null && entry.id != null) {
                client.getTextureManager().destroyTexture(entry.id);
            }
        } catch (final Throwable ignored) {
            // 客户端已经在关：GL 上下文没了，交给进程回收。
        }
    }

    // 生命周期接线（由 XiamenClient 在客户端初始化时调一次）

    /** 挂上「退出 / 断线 / 资源重载 → 清缓存」三个钩子。重复调用无害。 */
    public static synchronized void registerClientEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        try {
            ClientLifecycleEvents.CLIENT_STOPPING.register(client -> clear());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] sz route cache: could not hook client stopping", t);
        }
        try {
            ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] sz route cache: could not hook disconnect", t);
        }
        try {
            ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES)
                    .registerReloadListener(new CacheReloadListener());
        } catch (final Throwable t) {
            // 没有 resource-loader API 也能用：stillRegistered() 会在下次渲染时发现贴图已失效并重建。
            LteLog.LOGGER.warn("[lte] sz route cache: reload listener unavailable", t);
        }
    }

    /** 资源重载 → 丢掉全部深圳面板贴图（旧 GL id 已失效）。 */
    private static final class CacheReloadListener implements SimpleResourceReloadListener<Void> {

        @Override
        public Identifier getFabricId() {
            return new Identifier(NAMESPACE, "sz_route_cache");
        }

        @Override
        public CompletableFuture<Void> load(final ResourceManager manager, final Profiler profiler,
                                            final Executor executor) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> apply(final Void data, final ResourceManager manager,
                                             final Profiler profiler, final Executor executor) {
            try {
                clear();
            } catch (final Throwable t) {
                LteLog.LOGGER.warn("[lte] sz route cache: could not clear on reload", t);
            }
            return CompletableFuture.completedFuture(null);
        }
    }

    // BufferedImage → NativeImage

    /**
     * RGBA 转换：alpha 按「&lt; 64 丢弃、其余不透明」量化 —— 面板走 cutout 渲染层，
     * 半透明文字边缘不量化会发脏。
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
                // NativeImage 的 RGBA 是字节序 R,G,B,A → 小端整数正好是 ABGR
                nativeImage.setColor(x, y, ((quantized & 0xFF00FF00))
                        | ((quantized & 0x00FF0000) >>> 16)
                        | ((quantized & 0x000000FF) << 16));
            }
        }
        return nativeImage;
    }
}
