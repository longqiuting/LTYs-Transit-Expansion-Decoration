// 广告 GIF 动画：把资源包里的一张广告图拆成若干帧动态贴图，按帧延迟轮播。
//
// PIDS 与 PSD-LCD 共用：两者都只问「这一时刻该用哪张贴图 id」——
//   · 不是 GIF / 读不到 / 只有一帧 → 原样返回传入的 id（静态图行为完全不变）；
//   · 是 GIF → 返回该时刻那一帧的动态贴图 id。
// 这样调用方只需要把 getLight(image, false) 换成 getLight(frameOf(image, now), false)，
// 几何、亮度、渲染层全都不动。
//
// 为什么 PSD-LCD 也能用：广告在 PSD-LCD 上走「独立一层 quad」（见 PsdLcdRenderer#drawAdvertisement），
// 每秒换几次贴图 id 不会触发整屏位图重绘（那条 500ms 的重绘限流继续管时钟 / 到站信息）。
//
// <h2>三态 + 解码线程（不要把渲染线程卡在 ImageIO 上）</h2>
// 362 帧 688×386 的 GIF 光解码 + 合成就要几秒；以前是首次 frameOf 在渲染线程上做完，
// 于是「进存档 / 第一次转到这条广告」会卡一下。现在：
// <ol>
//   <li><b>STATIC</b>：不是 GIF（或解码失败）——frameOf 原样返回传入的 id；</li>
//   <li><b>DECODING</b>：已把任务丢给后台线程 {@code LteAdGif}（单线程 daemon）。
//       这段时间 frameOf 一直返回传入的 id，屏上先显示那张静态图（gif 的第一帧），
//       durationMs 返回 0（轮播按标语一轮走），绝不阻塞；</li>
//   <li><b>READY</b>：后台解码完、渲染线程已经建好贴图并注册，之后正常出帧。</li>
// </ol>
// 后台线程只做「读字节 + ImageIO 逐帧解码 + 合成 + 第一帧转 NativeImage」，
// <b>不碰 GL</b>；结果放进 {@link #DECODED}，由渲染线程在下一次 frameOf 里取走，
// 建 {@link NativeImageBackedTexture} + {@code registerTexture}（GL 只能在渲染线程），然后切 READY。
// 只解一次：{@link #PENDING} 挡住同一张图的重复提交。
// clear()（资源重载 / 断线）自增 {@link #generation}：旧任务回来发现代数不对就 close() 掉，绝不上屏。
//
// 缓存上限（防止玩家塞一个几千帧的 GIF 把显存打爆）：
//   · 单个动画 ≤ MAX_FRAMES 帧、像素总量按 MAX_PIXELS 等比缩一档；
//   · 整表最多 32 个动画，达到上限后只淘汰最久未使用的已完成项。
// 全部状态由 synchronized(CACHE) 保护；任何异常都回落到静态图，且只 warn 一行。
package dev.js.mtrheadlight.xiamen.pids;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.LinkedHashMap;
import java.util.Arrays;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

/** 广告 GIF 的帧贴图缓存（PIDS + PSD-LCD 共用）。 */
public final class AdAnimations {

    /** 单个动画最多多少帧（只做兜底：内存由像素预算控制）。 */
    private static final int MAX_FRAMES = 4000;
    /** 单个动画最多多少像素（宽 × 高 × 帧数）。 */
    private static final long MAX_PIXELS = 96_000_000L;
    /** 整表最多多少个动画（含「不是 GIF」的负缓存）。 */
    private static final int MAX_ANIMATIONS = 32;
    /** 读不到 delayTime 时按 1/10 秒算（GIF delayTime 的单位是 1/100 秒）。 */
    private static final int DEFAULT_DELAY_CS = 10;
    /** 帧贴图的命名空间（和广告图同一套，资源包也认）。 */
    private static final String NAMESPACE = "mtrlte";

    /** 每个图片 id 的当前状态（STATIC / DECODING / READY），全部受 {@link #CACHE} 锁保护。 */
    private static final Map<Identifier, Animation> CACHE = new LinkedHashMap<>(32, 0.75f, true);

    /** 已经提交给后台线程、还没回结果的图片 id（挡重复提交）。 */
    private static final Set<Identifier> PENDING = new HashSet<>();

    /** 后台解码完、等渲染线程建贴图的结果（只有渲染线程会消费）。 */
    private static final Map<Identifier, Decoded> DECODED = new HashMap<>();

    /** 已经 warn 过的图片 id（解码失败时只打一行，别每帧刷屏）。 */
    private static final Set<Identifier> WARNED = new HashSet<>();

    /** 资源重载代数：clear() 自增，旧解码任务据此丢弃结果。 */
    private static volatile int generation = 0;
    private static final Map<Identifier,Boolean> alternate = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean useAlternate(Identifier image) {
        if(alternate.size()>1024)alternate.clear();
        return alternate.computeIfAbsent(image,id->id.getPath().endsWith(".jpg") || id.getPath().endsWith(".jpeg")
                || dev.js.mtrheadlight.railing.RopeIconCache.external(id)
                || MinecraftClient.getInstance().getResourceManager().getResource(id).isEmpty());
    }

    /** 解码线程：单线程、daemon —— 一帧一帧解，不抢渲染线程的 CPU。 */
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "LteAdGif");
        thread.setDaemon(true);
        return thread;
    });

    private AdAnimations() {
    }

    /**
     * 这一时刻该用哪张贴图。
     *
     * <p>没缓存过 → 立刻把解码丢给后台线程，本次返回原图 id（静态图）；
     * 解码完成后由本方法（渲染线程）建贴图并切 READY。
     *
     * @param image 广告图 id（资源包里的 png / gif）
     * @param nowMs 当前时间（{@link System#currentTimeMillis()}）
     * @return 非 GIF / 解码中 / 解码失败 / 单帧 → 原样返回 {@code image}；GIF 就绪 → 该时刻的帧贴图 id
     */
    public static Identifier frameOf(final Identifier image, final long nowMs) {
        if (image == null) {
            return null;
        }
        if(useAlternate(image)) {
            var frame=dev.js.mtrheadlight.railing.RopeIconCache.frameOf(image.toString(),nowMs);
            return frame==null?image:frame;
        }
        synchronized (CACHE) {
            Animation animation = CACHE.get(image);
            if (animation == null) {
                // 首帧：只登记 + 丢后台任务，本次照样画静态图，不做任何解码。
                requestDecodeLocked(image);
                return image;
            }
            if (animation.state == Animation.State.DECODING) {
                // 后台可能已经回来了：这次调用顺手把贴图建好（渲染线程），不过就继续等。
                animation = promoteLocked(image);
                if (animation.state != Animation.State.READY) {
                    return image;
                }
            }
            if (animation.state != Animation.State.READY) {
                return image;
            }
            return animation.frameAt(nowMs);
        }
    }

    /**
     * 这张图的动画总时长（毫秒）。
     *
     * <p>{@code 0} = 静态图 / 解码失败 / 单帧 / <b>还在解码</b> —— 调用方据此决定「一轮停多久」。
     * 本方法<b>不会</b>触发解码。
     */
    public static long durationMs(final Identifier image) {
        if (image == null) {
            return 0L;
        }
        synchronized (CACHE) {
            final Animation animation = CACHE.get(image);
            if (animation == null || animation.state != Animation.State.READY) {
                return 0L;
            }
            return animation.totalMs;
        }
    }

    /** 资源重载 / 断线：把帧贴图全部注销，并作废还在跑的解码任务。 */
    public static void clear() {
        synchronized (CACHE) {
            clearLocked();
        }
    }

    // ------------------------------------------------------------------ 缓存 / 线程协调

    /** 登记一张还没解码过的图并丢给后台线程（只提交一次）。 */
    private static void requestDecodeLocked(final Identifier image) {
        if (PENDING.contains(image)) {
            return;
        }
        if (CACHE.size() >= MAX_ANIMATIONS) {
            var it = CACHE.entrySet().iterator();
            while (it.hasNext()) {
                var entry = it.next();
                if (PENDING.contains(entry.getKey())) continue;
                Decoded waiting = DECODED.remove(entry.getKey());
                if (waiting != null) waiting.close();
                entry.getValue().destroy();
                it.remove();
                break;
            }
            if (CACHE.size() >= MAX_ANIMATIONS) return;
        }
        PENDING.add(image);
        CACHE.put(image, Animation.DECODING);
        final int gen = generation;
        try {
            DECODER.execute(() -> decodeAsync(image, gen));
        } catch (final Throwable t) {
            // 线程池已经关了（客户端在退出）：退回静态图，别把异常漏出去。
            PENDING.remove(image);
            CACHE.put(image, Animation.STATIC);
            warnOnce(image, t);
        }
    }

    /** 后台线程：读资源 + 解码 + 合成，结果交给渲染线程（绝不在这里碰 GL）。 */
    private static void decodeAsync(final Identifier image, final int gen) {
        Decoded decoded = null;
        Throwable error = null;
        String limit = null;
        try {
            if (gen != generation) return;
            decoded = load(image, gen);
        } catch (final TooBig e) {
            limit = e.getMessage();
        } catch (final Throwable t) {
            error = t;
        }
        synchronized (CACHE) {
            if (gen != generation) {
                // 期间资源重载过：这份结果是旧资源的，直接扔掉（NativeImage 得自己关）。
                if (decoded != null) {
                    decoded.close();
                }
                return;
            }
            PENDING.remove(image);
            if (decoded != null) {
                DECODED.put(image, decoded);
                return;
            }
            // 不是 GIF / 单帧 / 超限 / 解码失败：负缓存，之后一律按静态图。
            if (error != null) {
                warnOnce(image, error);
            } else if (limit != null) {
                warnLimit(image, limit);
            }
            CACHE.put(image, Animation.STATIC);
        }
    }

    /**
     * 渲染线程：把后台已经解好的结果变成一张动态贴图。
     *
     * @return 当前状态（还没回来 = DECODING；成功 = READY；建贴图失败 = STATIC）
     */
    private static Animation promoteLocked(final Identifier image) {
        final Decoded decoded = DECODED.remove(image);
        if (decoded == null) {
            final Animation animation = CACHE.get(image);
            return animation == null ? Animation.STATIC : animation;
        }
        PENDING.remove(image);
        final Animation ready = register(image, decoded);
        final Animation result = ready == null ? Animation.STATIC : ready;
        CACHE.put(image, result);
        return result;
    }

    private static void clearLocked() {
        generation++;
        alternate.clear();
        for (final Animation animation : CACHE.values()) {
            animation.destroy();
        }
        CACHE.clear();
        for (final Decoded decoded : DECODED.values()) {
            decoded.close();
        }
        DECODED.clear();
        PENDING.clear();
        WARNED.clear();
    }

    private static void warnOnce(final Identifier image, final Throwable t) {
        if (WARNED.add(image)) {
            LteLog.LOGGER.warn("[lte] ad gif: cannot decode {}, keeping the static image", image, t);
        }
    }

    private static void warnLimit(final Identifier image, final String why) {
        if (WARNED.add(image)) {
            LteLog.LOGGER.warn("[lte] ad gif: {} is {}, keeping the static image", image, why);
        }
    }

    // ------------------------------------------------------------------ 读取 / 解码（后台线程）

    /**
     * 读资源并解码（<b>后台线程</b>：这里会读 13~44MB 的字节并逐帧解码，绝不能放渲染线程）。
     *
     * @return {@code null} = 不是 GIF（负缓存）；正常返回 = 帧表
     * @throws TooBig 超过帧数上限
     */
    private static Decoded load(final Identifier image, int gen) throws IOException {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return null;
        }
        final Optional<Resource> resource = client.getResourceManager().getResource(image);
        if (resource.isEmpty()) {
            return null;
        }
        try (InputStream raw = resource.get().getInputStream()) {
            byte[] signature = raw.readNBytes(4);
            if (!Arrays.equals(signature, new byte[]{'G', 'I', 'F', '8'})) return null;
            return decode(new java.io.SequenceInputStream(new ByteArrayInputStream(signature), raw), gen);
        }
    }

    private static Decoded decode(InputStream data, int gen) throws IOException {
        ImageReader reader = null;
        ImageInputStream iis = null;
        try {
            final Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
            if (!readers.hasNext()) {
                return null;
            }
            reader = readers.next();
            // **必须**是内存流：资源包里的字节来自 zip 流，不可回读；直接 createImageInputStream
            // 传进去时 GIF 读取器 seek 失败，结果是「一帧都读不出」→ 回落静态图。
            iis = new MemoryCacheImageInputStream(data);
            reader.setInput(iis, false);

            final int count;
            try {
                count = reader.getNumImages(true);
            } catch (final IOException e) {
                return null;
            }
            if (count <= 1) {
                return null;
            }
            if (count > MAX_FRAMES) {
                throw new TooBig("too many frames (" + count + " > " + MAX_FRAMES + ")");
            }
            // 画布尺寸取逻辑屏幕描述符（帧可能只是补丁，尺寸比画布小）
            final int[] canvasSize = canvasSizeOf(reader);
            final int screenW = canvasSize[0];
            final int screenH = canvasSize[1];
            if (screenW <= 0 || screenH <= 0) {
                return null;
            }
            // 超预算不再放弃：compose 里按像素预算等比缩一档
            return compose(reader, count, screenW, screenH, gen);
        } finally {
            if (iis != null) {
                try {
                    iis.close();
                } catch (final IOException ignored) {
                    // 关不掉不影响已解码的帧。
                }
            }
            if (reader != null) {
                reader.dispose();
            }
        }
    }

    /** 画布尺寸：先读 GIF 的逻辑屏幕描述符，读不到再退回第一帧尺寸。 */
    private static int[] canvasSizeOf(final ImageReader reader) {
        try {
            final javax.imageio.metadata.IIOMetadata meta = reader.getStreamMetadata();
            if (meta != null) {
                final Node root = meta.getAsTree(meta.getNativeMetadataFormatName());
                for (Node child = root.getFirstChild(); child != null; child = child.getNextSibling()) {
                    if (!"LogicalScreenDescriptor".equals(child.getNodeName())) {
                        continue;
                    }
                    final Node w = child.getAttributes().getNamedItem("logicalScreenWidth");
                    final Node h = child.getAttributes().getNamedItem("logicalScreenHeight");
                    if (w != null && h != null) {
                        return new int[]{Math.max(1, Integer.parseInt(w.getNodeValue())),
                                Math.max(1, Integer.parseInt(h.getNodeValue()))};
                    }
                }
            }
        } catch (final Throwable ignored) {
            // 元数据格式不认识：下面退回帧尺寸
        }
        try {
            return new int[]{reader.getWidth(0), reader.getHeight(0)};
        } catch (final Throwable t) {
            return new int[]{0, 0};
        }
    }

    /**
     * 逐帧解码并**自己合成**成整屏画面（照 GIF 的 disposal / 帧偏移规则）。
     *
     * <p>{@code reader.read(i)} 返回的往往只是这一帧的「补丁」（宽高 / 偏移都在
     * ImageDescriptor 里，透明像素表示「沿用上一帧」）。直接拿补丁当整帧会出现「只有一小块
     * 在动、其余变黑」。所以这里维护一张画布，按 graphic control 的 disposal 处理
     * none / restoreToBackgroundColor / restoreToPrevious 三种情况，再整屏转 NativeImage。
     */
    private static Decoded compose(final ImageReader reader, final int count,
                                   final int screenW, final int screenH, int gen) throws IOException {
        final long[] endsMs = new long[count];
        // 帧数多 / 尺寸大的 GIF（例如 362 帧 512²）先按像素预算缩一档再转贴图，
        // 否则光帧贴图就要几百 MB。缩放只在超预算时发生，小图完全不受影响。
        final long budget = MAX_PIXELS;
        final double fit = (double) budget / Math.max(1L, (long) screenW * screenH * count);
        final double scale = fit >= 1.0 ? 1.0 : Math.sqrt(fit);
        final GifFrame[] images = new GifFrame[count];
        final Int2IntOpenHashMap palette = new Int2IntOpenHashMap(256);
        BufferedImage canvas = new BufferedImage(screenW, screenH, BufferedImage.TYPE_INT_ARGB);
        BufferedImage savedBefore = null;
        FrameMeta previous = null;
        long totalMs = 0L;
        for (int i = 0; i < count; i++) {
            if (generation != gen) return null;
            FrameMeta meta;
            try {
                meta = metaOf(reader.getImageMetadata(i), screenW, screenH);
            } catch (final Throwable t) {
                // 元数据读不到：按「整屏、默认 100ms、不特殊处理」画。
                meta = FrameMeta.fallback(screenW, screenH);
            }

            // 上一帧的 disposal 在画这一帧之前生效。
            if (previous != null) {
                if (previous.disposal == FrameMeta.DISPOSE_BACKGROUND) {
                    clearRect(canvas, previous);
                } else if (previous.disposal == FrameMeta.DISPOSE_PREVIOUS && savedBefore != null) {
                    canvas = savedBefore;
                }
            }
            savedBefore = meta.disposal == FrameMeta.DISPOSE_PREVIOUS ? copyOf(canvas) : null;

            final BufferedImage patch = reader.read(i);
            if (patch != null) {
                final Graphics2D g = canvas.createGraphics();
                try {
                    g.drawImage(patch, meta.x, meta.y, null);
                } finally {
                    g.dispose();
                }
            }

            // 存一份快照（canvas 后面还会被下一帧改写）
            images[i] = GifFrame.pack(scale >= 0.999 ? canvas : scaled(canvas, scale), palette);
            totalMs += Math.max(1, meta.delayCs) * 10L;
            endsMs[i] = totalMs;
            previous = meta;
        }
        // 第一帧顺手转成 NativeImage（纯堆操作、不需要 GL），渲染线程直接拿它建贴图。
        return new Decoded(images, endsMs, totalMs, images[0].firstImage());
    }

    /** 等比缩小一张画布（只用于超预算的大 GIF）。 */
    private static BufferedImage scaled(final BufferedImage source, final double scale) {
        final int w = Math.max(1, (int) Math.round(source.getWidth() * scale));
        final int h = Math.max(1, (int) Math.round(source.getHeight() * scale));
        final BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = out.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    /** Exact ABGR frames. Most GIF canvases need only one palette byte per pixel.
     * High-colour canvases use RGB24 when opaque and ABGR32 when transparent. */
    private record GifFrame(int width, int height, int[] colors, byte[] indices, byte[] rgb) {
        static GifFrame pack(BufferedImage frame, Int2IntOpenHashMap lookup) {
            // Both compose() and scaled() create tightly packed TYPE_INT_ARGB canvases.
            int[] pixels = ((DataBufferInt)frame.getRaster().getDataBuffer()).getData();
            int[] palette = new int[256];
            byte[] indices = new byte[pixels.length];
            lookup.clear();
            lookup.defaultReturnValue(-1);
            int size = 0;
            for (int i = 0; i < pixels.length; i++) {
                int argb = pixels[i];
                int index = lookup.get(argb);
                if (index < 0) {
                    if (size == 256) {
                        int mask = -1;
                        for (int pixel : pixels) mask &= pixel;
                        if ((mask >>> 24) == 255) {
                            byte[] rgb = new byte[3 * pixels.length];
                            int offset = 0;
                            for (int pixel : pixels) {
                                rgb[offset++] = (byte)(pixel >>> 16);
                                rgb[offset++] = (byte)(pixel >>> 8);
                                rgb[offset++] = (byte)pixel;
                            }
                            return new GifFrame(frame.getWidth(), frame.getHeight(), null, null, rgb);
                        }
                        int[] raw = new int[pixels.length];
                        for (int j = 0; j < raw.length; j++) raw[j] = abgr(pixels[j]);
                        return new GifFrame(frame.getWidth(), frame.getHeight(), raw, null, null);
                    }
                    index = size++;
                    lookup.put(argb, index);
                    palette[index] = abgr(argb);
                }
                indices[i] = (byte)index;
            }
            return new GifFrame(frame.getWidth(), frame.getHeight(), Arrays.copyOf(palette, size), indices, null);
        }

        private static int abgr(int c) {
            return (c & 0xff00ff00) | ((c & 255) << 16) | ((c >>> 16) & 255);
        }

        void write(NativeImage target) {
            int i = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++, i++) {
                    int c;
                    if (rgb != null) {
                        int p = i * 3;
                        c = 0xff000000 | (rgb[p] & 255) | ((rgb[p+1] & 255) << 8) | (rgb[p+2] << 16);
                    } else {
                        c = indices == null ? colors[i] : colors[indices[i] & 255];
                    }
                    target.setColor(x, y, c);
                }
            }
        }

        NativeImage firstImage() {
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, width, height, false);
            try {
                write(image);
                return image;
            } catch (Throwable t) {
                image.close();
                throw t;
            }
        }
    }

    // ------------------------------------------------------------------ 注册（渲染线程）

    /**
     * 注册成**一张**动态贴图（和方速一样：所有帧共用一个 id，换帧时只重传这一张）。
     *
     * <p>362 帧 × 512² 如果每帧一张贴图就是 376MB 显存；共用一张只有一帧的显存，
     * 帧数据留在堆里（GifFrame）。
     *
     * <p><b>只能在渲染线程调</b>：{@code registerTexture} 会做 GL 上传。
     */
    private static Animation register(final Identifier image, final Decoded decoded) {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            decoded.close();
            return null;
        }
        final TextureManager textures = client.getTextureManager();
        final Identifier id = new Identifier(NAMESPACE, "ad_gif/" + image.getNamespace() + "/" + image.getPath());
        try {
            final NativeImage first = decoded.first;
            final NativeImageBackedTexture texture = new NativeImageBackedTexture(first);
            textures.registerTexture(id, texture);
            // 解码是在后台线程做的，这一行是「真的上屏了」的那一步：只在渲染线程打一次。
            LteLog.LOGGER.info("[lte] ad gif: {} frames={} {}x{} total={}ms",
                    image, decoded.frames.length, first.getWidth(), first.getHeight(), decoded.totalMs);
            return new Animation(Animation.State.READY, id, texture, decoded.frames,
                    decoded.endsMs, decoded.totalMs);
        } catch (final Throwable t) {
            try {
                textures.destroyTexture(id);
            } catch (final Throwable ignored) {
                // 已经关掉的贴图再关一次也没关系。
            }
            decoded.close();
            warnOnce(image, t);
            return null;
        }
    }

    // ------------------------------------------------------------------ 帧元数据

    private static void clearRect(final BufferedImage canvas, final FrameMeta meta) {
        final Graphics2D g = canvas.createGraphics();
        try {
            g.setComposite(AlphaComposite.Clear);
            g.fillRect(meta.x, meta.y, Math.max(1, meta.w), Math.max(1, meta.h));
        } finally {
            g.dispose();
        }
    }

    private static BufferedImage copyOf(final BufferedImage source) {
        final BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = copy.createGraphics();
        try {
            g.setComposite(AlphaComposite.Src);
            g.drawImage(source, 0, 0, null);
        } finally {
            g.dispose();
        }
        return copy;
    }

    /**
     * 读一帧的 ImageDescriptor（位置 / 大小）、GraphicControlExtension（delay / disposal）。
     * 任何字段缺失都用整屏 + 100ms + 不特殊处理兜底。
     */
    private static FrameMeta metaOf(final IIOMetadata metadata, final int screenW, final int screenH) {
        if (metadata == null) {
            return FrameMeta.fallback(screenW, screenH);
        }
        int x = 0;
        int y = 0;
        int w = screenW;
        int h = screenH;
        int delayCs = DEFAULT_DELAY_CS;
        int disposal = FrameMeta.DISPOSE_NONE;
        try {
            final Node root = metadata.getAsTree("javax_imageio_gif_image_1.0");
            for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
                final String name = node.getNodeName();
                final NamedNodeMap attributes = node.getAttributes();
                if (attributes == null) {
                    continue;
                }
                if ("ImageDescriptor".equals(name)) {
                    x = intAttr(attributes, "imageLeftPosition", x);
                    y = intAttr(attributes, "imageTopPosition", y);
                    w = intAttr(attributes, "imageWidth", w);
                    h = intAttr(attributes, "imageHeight", h);
                } else if ("GraphicControlExtension".equals(name)) {
                    delayCs = intAttr(attributes, "delayTime", delayCs);
                    final Node disposalNode = attributes.getNamedItem("disposalMethod");
                    if (disposalNode != null) {
                        disposal = FrameMeta.disposalOf(disposalNode.getNodeValue());
                    }
                }
            }
        } catch (final Throwable ignored) {
            // 元数据坏了就按上面兜底值画。
        }
        return new FrameMeta(x, y, w, h, delayCs <= 0 ? DEFAULT_DELAY_CS : delayCs, disposal);
    }

    private static int intAttr(final NamedNodeMap attributes, final String name, final int fallback) {
        try {
            final Node node = attributes.getNamedItem(name);
            if (node == null || node.getNodeValue() == null) {
                return fallback;
            }
            return Integer.parseInt(node.getNodeValue().trim());
        } catch (final Throwable ignored) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------ 数据结构

    /** 超过帧数上限：退回静态图（只 warn 一行）。 */
    private static final class TooBig extends RuntimeException {
        TooBig(final String why) {
            super(why, null, false, false);
        }
    }

    /** 后台线程交出来的成品：帧表 + 每帧毫秒数 + 总时长 + 第一帧的 NativeImage。 */
    private static final class Decoded {
        final GifFrame[] frames;
        final long[] endsMs;
        final long totalMs;
        final NativeImage first;

        Decoded(final GifFrame[] frames, final long[] endsMs, final long totalMs,
                final NativeImage first) {
            this.frames = frames;
            this.endsMs = endsMs;
            this.totalMs = totalMs;
            this.first = first;
        }

        /** 结果被丢弃（资源重载 / 注册失败）时把堆外内存还回去。 */
        void close() {
            try {
                first.close();
            } catch (final Throwable ignored) {
                // 已经关过一次也无所谓。
            }
        }
    }

    /** 一帧的绘制信息。 */
    private static final class FrameMeta {
        static final int DISPOSE_NONE = 0;
        static final int DISPOSE_BACKGROUND = 1;
        static final int DISPOSE_PREVIOUS = 2;

        final int x;
        final int y;
        final int w;
        final int h;
        final int delayCs;
        final int disposal;

        FrameMeta(final int x, final int y, final int w, final int h,
                  final int delayCs, final int disposal) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.delayCs = delayCs;
            this.disposal = disposal;
        }

        static FrameMeta fallback(final int screenW, final int screenH) {
            return new FrameMeta(0, 0, screenW, screenH, DEFAULT_DELAY_CS, DISPOSE_NONE);
        }

        static int disposalOf(final String value) {
            if (value == null) {
                return DISPOSE_NONE;
            }
            return switch (value.trim()) {
                case "restoreToBackgroundColor" -> DISPOSE_BACKGROUND;
                case "restoreToPrevious" -> DISPOSE_PREVIOUS;
                default -> DISPOSE_NONE;
            };
        }
    }

    /** 一个动画的三态：STATIC（负缓存）/ DECODING（后台在解）/ READY（有帧表 + 贴图）。 */
    private static final class Animation {

        enum State {
            STATIC,
            DECODING,
            READY
        }

        static final Animation STATIC = new Animation(State.STATIC, null, null, null, null, 0L);
        static final Animation DECODING = new Animation(State.DECODING, null, null, null, null, 0L);

        final State state;
        final Identifier id;
        final NativeImageBackedTexture texture;
        final GifFrame[] frames;
        final long[] endsMs;
        final long totalMs;
        /** 已经上传的是第几帧（-1 = 还没传过）。 */
        private int shown = 0; // NativeImageBackedTexture registers the first frame.

        Animation(final State state, final Identifier id, final NativeImageBackedTexture texture,
                  final GifFrame[] frames, final long[] endsMs, final long totalMs) {
            this.state = state;
            this.id = id;
            this.texture = texture;
            this.frames = frames;
            this.endsMs = endsMs;
            this.totalMs = totalMs;
        }

        Identifier frameAt(final long elapsedMs) {
            if (id == null || frames == null || frames.length == 0) {
                return null;
            }
            if (frames.length == 1 || totalMs <= 0L) {
                return id;
            }
            long t = Math.floorMod(elapsedMs, totalMs);
            if (t < endsMs[shown] && (shown == 0 || t >= endsMs[shown - 1])) return id;
            int result = Arrays.binarySearch(endsMs, t + 1);
            int index = result < 0 ? -result - 1 : result;
            if (upload(index)) shown = index;
            return id;
        }

        /** 把第 index 帧写进那张贴图并上传（帧尺寸一致：都来自同一个 canvas）。 */
        private boolean upload(final int index) {
            try {
                NativeImage target = texture.getImage();
                if (target == null) return false;
                frames[index].write(target);
                texture.upload();
                return true;
            } catch (Throwable t) {
                warnOnce(id, t);
                return false;
            }
        }

        void destroy() {
            if (id == null) {
                return;
            }
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client == null) {
                return;
            }
            try {
                client.getTextureManager().destroyTexture(id);
            } catch (final Throwable ignored) {
                // 客户端已经在关：GL 上下文没了，交给进程回收。
            }
        }
    }
}
