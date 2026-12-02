// 深圳屏蔽门线路图 / 门上方车站面板的「独立纹理缓存 + 独立注册表」。
//
// 为什么必须独立（方案 A，结构隔离）：
//   MTR 的 ClientCache 是按 platformId + 面板参数缓存纹理的全局表。同一个站台上既可能摆
//   厦门的门、也可能摆深圳的门，两者的 platformId / 宽高完全一样 —— 只要共用一个缓存键，
//   谁先生成就一直显示谁那张图（这就是「深圳串成厦门」的根因）。旧实现靠 volatile 的
//   “最近一次品牌” 兜底，而线路图是在 ForkJoinPool 线程上画的，两个品牌交错渲染时必然串。
//
//   这里改成天津地铁那套结构隔离：深圳自己一套 ResourceLocation（mtrlte:dynamic/sz_*），
//   自己生成、自己注册 TextureManager、自己清缓存。纹理键里带 站台 + 部件 + 方向 + 宽高比，
//   完全不经过 MTR 的 route_map_* 键，也不经过厦门那套 XiamenRouteStrip 的品牌判断 ——
//   厦门和深圳的图在数据结构上就不可能互相覆盖。
//
// 线程约定：register 只能在客户端主线程（渲染线程）调用，所以本类所有入口
// 都要求在主线程执行；不满足时返回 null（调用方这一帧不画，下一帧再画）。
//
// Forge 侧事件替换（与 Fabric 的对应关系）：
//   ClientLifecycleEvents.CLIENT_STOPPING        → 无等价事件；退出时 GL 上下文由进程回收，
//                                                  只保留下面两条（见 ForgeEvents 注释）；
//   ClientPlayConnectionEvents.DISCONNECT        → ClientPlayerNetworkEvent.LoggingOut；
//   额外补 LevelEvent.Unload（客户端世界卸载，单人存档退出 / 换维度）；
//   ResourceManagerHelper#registerReloadListener → RegisterClientReloadListenersEvent（mod 总线）。
package dev.js.mtrheadlight.xiamen.sz;

import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

import com.mojang.blaze3d.platform.NativeImage;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.DynamicTexScale;
import dev.js.mtrheadlight.xiamen.ShenzhenDirectionArrow;
import dev.js.mtrheadlight.xiamen.ShenzhenDirectionPanel;
import dev.js.mtrheadlight.xiamen.ShenzhenRouteMap;
import dev.js.mtrheadlight.xiamen.XiamenDirectionArrow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 深圳专用线路图 / 面板纹理缓存。<b>一张图 = 一个 ResourceLocation</b>。
 *
 * <h2>缓存键的构成</h2>
 * <pre>
 *   key = 品牌(sz|xm) | 部件(top|glass|direction) | platformId | 方向(0..3) | Float.floatToIntBits(aspectRatio) | 动态纹理档位(0..7)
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
 *   <li>{@link ClientPlayerNetworkEvent.LoggingOut}：断线 / 换世界（别把上一张存档的旧图带过去）；</li>
 *   <li>{@link LevelEvent.Unload}（仅客户端侧）：单人存档退出 / 换维度时世界卸载；</li>
 *   <li>资源重载（F3+T / 换资源包，见 {@link RegisterClientReloadListenersEvent}）：
 *       TextureManager 会把动态贴图一起关掉，旧 GL id 失效，必须重建；这里连缓存表一起清掉。</li>
 * </ul>
 * 客户端退出（Fabric 的 {@code CLIENT_STOPPING}）在 Forge 里没有等价事件，进程退出时
 * GL 上下文整体消失，不需要单独清。
 * 清空只销毁自己注册的贴图，别的模组 / MTR 的贴图一张都不碰。
 */
public final class ShenzhenRouteCache {

    /** 与 {@code mods.toml} 的 mod id 一致。 */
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

    private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();

    /**
     * 最多缓存多少张动态纹理。每张 = 面板高度 × 宽高比 × 4 字节，48 条把显存占用钉在上限内；
     * 超出按「最近最少使用」整条释放（TextureManager.release）。
     */
    private static final int MAX_ENTRIES = 48;

    /** 上一次生成用的 MTR 动态纹理档位；玩家改设置后整表清掉重画。 */
    private static volatile int lastResolution = Integer.MIN_VALUE;

    private static volatile boolean warned;

    private ShenzhenRouteCache() {
    }

    /** 只画一张位图的东西：给 {@link ShenzhenRouteData} 出图。{@code transparent} = 吊板透明底 / 玻璃白底。 */
    @FunctionalInterface
    private interface Painter {
        BufferedImage paint(ShenzhenRouteData data, int direction, float aspectRatio, boolean transparent);
    }

    /** 一张注册进 TextureManager 的贴图。 */
    private static final class Entry {
        final ResourceLocation id;
        final DynamicTexture texture;
        /** 最近一次被取用的时间（LRU 淘汰依据）。 */
        volatile long lastUse;

        Entry(final ResourceLocation id, final DynamicTexture texture) {
            this.id = id;
            this.texture = texture;
        }
    }

    // ------------------------------------------------------------------
    // 对外入口：两个渲染器各调一个，品牌 / 部件由调用点写死，不做运行期判断。
    // ------------------------------------------------------------------

    /**
     * 吊板（全高）上那块「本站 / 上一站 / 下一站」面板。
     *
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 ResourceLocation；{@code null} = 这一帧不画
     */
    public static ResourceLocation stationPanel(final long platformId, final int direction, final float aspectRatio,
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
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 ResourceLocation；{@code null} = 这一帧不画
     */
    public static ResourceLocation routeMap(final long platformId, final int direction, final float aspectRatio,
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
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 ResourceLocation；{@code null} = 这一帧不画
     */
    public static ResourceLocation directionArrow(final long platformId, final int direction,
                                                  final float aspectRatio, final boolean transparent) {
        return get(BRAND_SHENZHEN, KIND_DIRECTION, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> ShenzhenDirectionArrow.paint(
                        data.terminalCjk, data.terminalEn, data.lineRgb, data.lineNumber,
                        dir, aspect, clear));
    }

    /**
     * 厦门款「往 XX 方向」段（下一站 + 方向，不再交给 MTR 的 {@code RenderType.ARROW}）。
     *
     * <p>数据和深圳同一份（{@link ShenzhenRouteData} 只读 MTR 的 {@code ClientData}，本来就与品牌无关），
     * 但<b>缓存键带品牌 {@code xm}</b>，和深圳那张分开存 —— 同站台同方向也不会互相顶。</p>
     *
     * @param direction MTR 的 {@code ARROW_DIRECTION} 原值（0/1/2/3）
     * @return 可直接交给 {@code RenderTrains.scheduleRender} 的 ResourceLocation；{@code null} = 这一帧不画
     */
    public static ResourceLocation xiamenDirectionArrow(final long platformId, final int direction,
                                                        final float aspectRatio, final boolean transparent) {
        return get(BRAND_XIAMEN, KIND_DIRECTION, platformId, direction, aspectRatio, transparent,
                (data, dir, aspect, clear) -> XiamenDirectionArrow.paint(
                        data.terminalCjk, data.terminalEn, data.nextCjk, data.nextEn,
                        data.lineRgb, dir, aspect, clear));
    }

    // ------------------------------------------------------------------
    // 缓存主体
    // ------------------------------------------------------------------

    private static ResourceLocation get(final String brand, final char kind, final long platformId,
                                        final int direction, final float aspectRatio, final boolean transparent,
                                        final Painter painter) {
        if (platformId == 0L || !(aspectRatio > 0.05f)) {
            return null;
        }
        final Minecraft client = Minecraft.getInstance();
        if (client == null || !client.isSameThread()) {
            // register 只能在客户端主线程：别的线程这一帧就先不画。
            return null;
        }
        final int dir = direction & 0x3;
        final int resolution = DynamicTexScale.resolution();
        if (resolution != lastResolution) {
            // 玩家在 MTR 设置里改了「动态纹理分辨率」：旧尺寸的贴图全部作废。
            lastResolution = resolution;
            clear();
        }
        final int aspectBits = Float.floatToIntBits(aspectRatio);
        final String key = brand + "|" + kind + "|" + (transparent ? "tr" : "op") + "|" + platformId + "|"
                + dir + "|" + Integer.toHexString(aspectBits) + "|r" + resolution;

        final Entry existing = ENTRIES.get(key);
        if (existing != null) {
            if (stillRegistered(client, existing)) {
                existing.lastUse = System.nanoTime();
                return existing.id;
            }
            // 资源重载把动态贴图关了：旧的作废，下面按同一个 id 重新注册。
            ENTRIES.remove(key);
            destroy(client, existing);
        }

        try {
            final ShenzhenRouteData data = ShenzhenRouteData.load(platformId);
            if (data == null) {
                return null;
            }
            if (kind != KIND_TOP && !data.hasRoute()) {
                return null;
            }
            final BufferedImage image = painter.paint(data, dir, aspectRatio, transparent);
            if (image == null) {
                return null;
            }
            final ResourceLocation id = idOf(brand, kind, platformId, dir, aspectBits, transparent, resolution);
            final DynamicTexture texture = new DynamicTexture(toNativeImage(image));
            client.getTextureManager().register(id, texture);
            final Entry entry = new Entry(id, texture);
            entry.lastUse = System.nanoTime();
            ENTRIES.put(key, entry);
            evictIfNeeded(client);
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
     * <p>ResourceLocation 的 path 只允许小写字母 / 数字 / {@code _ - . /}，所以站台 id 用 36 进制、
     * 宽高比用 {@link Float#floatToIntBits(float)} 的 16 进制（都是合法字符，且不会撞）。
     * 品牌在最前面一节，所以深圳的 {@code sz_d2_…} 和厦门的 {@code xm_d2_…} 是两张不同的图。</p>
     */
    private static ResourceLocation idOf(final String brand, final char kind, final long platformId,
                                         final int direction, final int aspectBits, final boolean transparent,
                                         final int resolution) {
        final String path = "dynamic/" + brand + "_" + kind + (transparent ? "t" : "w") + direction
                + "_" + Long.toString(platformId, 36)
                + "_" + Integer.toHexString(aspectBits)
                + "_r" + resolution;
        return new ResourceLocation(NAMESPACE, path);
    }

    /** 超过 {@link #MAX_ENTRIES} 时按最近使用时间淘汰最旧的条目（只销毁本类注册的贴图）。 */
    private static void evictIfNeeded(final Minecraft client) {
        while (ENTRIES.size() > MAX_ENTRIES) {
            String oldestKey = null;
            Entry oldest = null;
            for (final Map.Entry<String, Entry> candidate : ENTRIES.entrySet()) {
                final Entry value = candidate.getValue();
                if (oldest == null || value.lastUse < oldest.lastUse) {
                    oldest = value;
                    oldestKey = candidate.getKey();
                }
            }
            if (oldestKey == null || !ENTRIES.remove(oldestKey, oldest)) {
                return;
            }
            destroy(client, oldest);
        }
    }

    private static boolean stillRegistered(final Minecraft client, final Entry entry) {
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
        final Minecraft client = Minecraft.getInstance();
        for (final Entry entry : ENTRIES.values()) {
            destroy(client, entry);
        }
        ENTRIES.clear();
    }

    private static void destroy(final Minecraft client, final Entry entry) {
        try {
            if (client != null && entry.id != null) {
                client.getTextureManager().release(entry.id);
            }
        } catch (final Throwable ignored) {
            // 客户端已经在关：GL 上下文没了，交给进程回收。
        }
    }

    // ------------------------------------------------------------------
    // 生命周期接线
    // ------------------------------------------------------------------

    /**
     * Forge 侧不需要手动挂钩子：{@link ForgeEvents} 由 {@code @Mod.EventBusSubscriber}
     * 在模组加载时自动注册到 Forge 总线。
     *
     * <p>保留这个入口只是为了与 Fabric 侧同构（{@code XiamenClient} 会调一次），
     * 重复调用无副作用。</p>
     */
    public static void registerClientEvents() {
        // 事件由 ForgeEvents 静态注册，这里无事可做。
    }

    /**
     * Forge 事件接线（客户端专属）。
     *
     * <p>只做「清缓存」，顺序无关，因此不需要 {@code EventPriority}。</p>
     */
    @Mod.EventBusSubscriber(modid = NAMESPACE, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeEvents {

        private ForgeEvents() {
        }

        /** {@code ClientPlayConnectionEvents.DISCONNECT} → {@code ClientPlayerNetworkEvent.LoggingOut}。 */
        @SubscribeEvent
        public static void onLoggingOut(final ClientPlayerNetworkEvent.LoggingOut event) {
            clear();
        }

        /** 客户端世界卸载（单人存档退出 / 换维度）：贴图和存档一起作废。 */
        @SubscribeEvent
        public static void onLevelUnload(final LevelEvent.Unload event) {
            try {
                if (event.getLevel() != null && event.getLevel().isClientSide()) {
                    clear();
                }
            } catch (final Throwable ignored) {
                // 世界卸载期间拿不到状态就跳过，下次渲染的 stillRegistered() 会兜底重建。
            }
        }
    }

    /**
     * 资源重载 → 丢掉全部深圳面板贴图（旧 GL id 已失效）。
     *
     * <p>Fabric 的 {@code ResourceManagerHelper.get(CLIENT_RESOURCES).registerReloadListener(...)}
     * → Forge 的 {@link RegisterClientReloadListenersEvent}。清缓存放到 barrier 之后的
     * game 执行器上跑，与 Fabric {@code SimpleResourceReloadListener.apply} 的时机一致。</p>
     */
    @Mod.EventBusSubscriber(modid = NAMESPACE, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {

        private ModEvents() {
        }

        @SubscribeEvent
        public static void onRegisterReloadListeners(final RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((barrier, manager, prepareProfiler, applyProfiler,
                                          backgroundExecutor, gameExecutor) ->
                    CompletableFuture.completedFuture((Void) null)
                            .thenCompose(barrier::wait)
                            .thenCompose(ignored -> CompletableFuture.runAsync(() -> {
                                try {
                                    clear();
                                } catch (final Throwable t) {
                                    LteLog.LOGGER.warn("[lte] sz route cache: could not clear on reload", t);
                                }
                            }, gameExecutor)));
        }
    }

    // ------------------------------------------------------------------
    // BufferedImage → NativeImage
    // ------------------------------------------------------------------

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
                nativeImage.setPixelRGBA(x, y, ((quantized & 0xFF00FF00))
                        | ((quantized & 0x00FF0000) >>> 16)
                        | ((quantized & 0x000000FF) << 16));
            }
        }
        return nativeImage;
    }
}
