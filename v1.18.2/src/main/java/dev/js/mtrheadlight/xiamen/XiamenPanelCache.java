// 厦门面板贴图缓存：把 XiamenRouteStrip 画出来的 NativeImage 注册成可 scheduleRender 的 Identifier。
//
// 1.19.4 首批不经过 MTR 的 route_map 缓存（原 1.20.1 用 mixin 拦 RouteMapGenerator），
// 而是由我们自己的渲染器直接 scheduleRender —— 所以每张图需要一个自己的 Identifier。
// 缓存键 = 部件(顶/玻璃/方向) + platformId + 方向(0..3) + 宽高比 + 透明底。
package dev.js.mtrheadlight.xiamen;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

import dev.js.mtrheadlight.LteLog;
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

/** 厦门线路图 / 方向面板的独立纹理缓存。一张图 = 一个 Identifier。 */
public final class XiamenPanelCache {

    private static final String NAMESPACE = "mtrlte";

    /** 部件字符：吊板线路图 / 玻璃线路图 / 方向面板 / 站名板。 */
    private static final char KIND_TOP = 't';
    private static final char KIND_GLASS = 'g';
    private static final char KIND_DIRECTION = 'd';
    /** 站名板（门洞正上方那一格）：透明底 = 吊板，白底 = 半高玻璃。 */
    private static final char KIND_STATION = 's';

    private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();

    private static volatile boolean warned;
    private static boolean eventsRegistered;

    private XiamenPanelCache() {
    }

    /** 只画一张位图的东西。{@code null} = 这一帧不画。 */
    @FunctionalInterface
    private interface Painter {
        NativeImage paint();
    }

    private static final class Entry {
        final Identifier id;
        final NativeImageBackedTexture texture;

        Entry(final Identifier id, final NativeImageBackedTexture texture) {
            this.id = id;
            this.texture = texture;
        }
    }

    // ------------------------------------------------------------------
    // 对外入口
    // ------------------------------------------------------------------

    /** 吊板（全高）线路图：透明底。 */
    public static Identifier topPanel(final long platformId, final int direction, final float aspectRatio) {
        return get(KIND_TOP, platformId, direction, aspectRatio, true,
                () -> XiamenRouteStrip.paint(platformId, false, (direction & 0x3) == 2, aspectRatio, true));
    }

    /** 半高玻璃线路图：白底。 */
    public static Identifier glassPanel(final long platformId, final int direction, final float aspectRatio) {
        return get(KIND_GLASS, platformId, direction, aspectRatio, false,
                () -> XiamenRouteStrip.paint(platformId, false, (direction & 0x3) == 2, aspectRatio, false));
    }

    /** 半高玻璃「往 XX 方向」段：白底。 */
    public static Identifier directionPanel(final long platformId, final int direction, final float aspectRatio) {
        final int dir = direction & 0x3;
        return get(KIND_DIRECTION, platformId, dir, aspectRatio, false,
                () -> XiamenRouteStrip.directionArrow(platformId, (dir & 1) != 0, (dir & 2) != 0,
                        true, aspectRatio));
    }

    /**
     * 站名板（门洞正上方那一格）：自绘「透明底 + 黑字」（吊板）或「白底 + 黑字」（半高玻璃），
     * 中文大字在上、英文小字在下、水平居中 —— 与 1.20.1 的 {@code RouteMapGenerator#generateStationName}
     * 观感一致。旧版 MTR 3.2.2 只有白底单行的 {@code getSingleRowStationName}，贴在吊板上就是一块大白板。
     *
     * @param transparent {@code true} = 透明底（吊板，白板来自方块模型）；{@code false} = 白底（半高玻璃）
     */
    public static Identifier stationPlate(final long platformId, final float aspectRatio,
                                          final boolean transparent) {
        return get(KIND_STATION, platformId, 0, aspectRatio, transparent,
                () -> XiamenRouteStrip.stationPlate(platformId, aspectRatio, transparent));
    }

    /**
     * 玻璃上的「本站站名」段：直接用 MTR 已经缓存好的白底黑字贴图（{@code getSingleRowStationName}），
     * 白底 + 单行。现在只作 {@link #stationPlate} 失败时的兜底；这张图不归我们注册，
     * 所以不走本类缓存表。
     */
    public static Identifier stationName(final long platformId, final float aspectRatio) {
        try {
            return mtr.client.ClientData.DATA_CACHE
                    .getSingleRowStationName(platformId, aspectRatio).resourceLocation;
        } catch (Throwable t) {
            return null;
        }
    }

    /** MTR 自己的线路图（我们画不出来时的兜底）。 */
    public static Identifier mtrRouteMap(final long platformId, final boolean flip, final float aspectRatio,
                                        final boolean transparent) {
        try {
            return mtr.client.ClientData.DATA_CACHE
                    .getRouteMap(platformId, flip, false, aspectRatio, transparent).resourceLocation;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // 缓存主体
    // ------------------------------------------------------------------

    private static Identifier get(final char kind, final long platformId, final int direction,
                                  final float aspectRatio, final boolean transparent, final Painter painter) {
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
        final String key = kind + "|" + (transparent ? "tr" : "op") + "|" + platformId + "|"
                + dir + "|" + Integer.toHexString(aspectBits);

        final Entry existing = ENTRIES.get(key);
        if (existing != null) {
            if (stillRegistered(client, existing)) {
                return existing.id;
            }
            ENTRIES.remove(key);
            destroy(client, existing);
        }

        try {
            final NativeImage image;
            try {
                image = painter.paint();
            } catch (Throwable t) {
                return null;
            }
            if (image == null) {
                return null;
            }
            final Identifier id = idOf(kind, platformId, dir, aspectBits, transparent);
            final NativeImageBackedTexture texture = new NativeImageBackedTexture(image);
            client.getTextureManager().registerTexture(id, texture);
            ENTRIES.put(key, new Entry(id, texture));
            return id;
        } catch (final Throwable t) {
            if (!warned) {
                warned = true;
                LteLog.LOGGER.warn("[lte] xiamen panel cache: cannot build the panel texture", t);
            }
            return null;
        }
    }

    /** {@code mtrlte:dynamic/xm_<t|g|d><dir>_<platformId base36>_<aspect bits hex>}。 */
    private static Identifier idOf(final char kind, final long platformId, final int direction,
                                   final int aspectBits, final boolean transparent) {
        final String path = "dynamic/xm_" + kind + (transparent ? "t" : "w") + direction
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

    /** 清空所有本类注册的贴图（只销毁自己的）。 */
    public static void clear() {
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

    // ------------------------------------------------------------------
    // 生命周期接线（客户端初始化时调一次）
    // ------------------------------------------------------------------

    /** 挂上「退出 / 断线 / 资源重载 → 清缓存」三个钩子。重复调用无害。 */
    public static synchronized void registerClientEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        try {
            ClientLifecycleEvents.CLIENT_STOPPING.register(client -> clear());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen panel cache: could not hook client stopping", t);
        }
        try {
            ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen panel cache: could not hook disconnect", t);
        }
        try {
            ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES)
                    .registerReloadListener(new CacheReloadListener());
        } catch (final Throwable t) {
            // 没有 resource-loader API 也能用：stillRegistered() 会在下次渲染时发现贴图已失效并重建。
            LteLog.LOGGER.warn("[lte] xiamen panel cache: reload listener unavailable", t);
        }
    }

    /** 资源重载 → 丢掉全部面板贴图（旧 GL id 已失效）。 */
    private static final class CacheReloadListener implements SimpleResourceReloadListener<Void> {

        @Override
        public Identifier getFabricId() {
            return new Identifier(NAMESPACE, "xiamen_panel_cache");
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
                LteLog.LOGGER.warn("[lte] xiamen panel cache: could not clear on reload", t);
            }
            return CompletableFuture.completedFuture(null);
        }
    }
}
