// PSD-LCD 挂板的动态贴图缓存：Java2D 画好的整屏 → NativeImage → 注册成动态贴图。
//
// 为什么要有这一层：整屏是一张 Java2D 位图（见 PsdLcdPainter），游戏里要把它当贴图贴在
// 面板上。这里负责「一个方块实体一张动态贴图」，并且做到：
//   · 内容没变就不重画（时钟 / 倒计时都是分钟级，一分钟一次就够）；
//   · 重画时逐像素**只写变化的像素**（4 段屏 4160×320 = 133 万像素，全写会掉帧）；
//   · 30 秒没人用的贴图自动注销，拆屏 / 换维度不会泄漏。
package dev.js.mtrheadlight.xiamen.pids;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.awt.image.SinglePixelPackedSampleModel;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

/** 方块实体 ↔ 动态贴图。键是「维度 + 锚点坐标 + 段数」。 */
public final class PsdLcdTextures {

    /** 多久没人渲染就注销（ms）。拆屏 / 走远之后贴图自然回收。 */
    private static final long TTL_MS = 30_000L;

    private static final Map<String, Entry> ENTRIES = new HashMap<>();

    private static boolean warned;

    private PsdLcdTextures() {
    }

    /** 一张动态贴图 + 上一帧的位图（用来做像素差分）。 */
    static final class Entry {
        Identifier id;
        NativeImageBackedTexture texture;
        int width;
        int height;
        String hash = "";
        RegionalPidsPainter.Board regionalBoard;
        int generation;
        /** 上一帧的 ARGB 像素（脏矩形比较用；不再对 BufferedImage 反复 getRGB）。 */
        int[] lastPixels;
        /** 滚动标语那张小贴图上一帧画到第几像素（用它决定「这一帧要不要重画 / 重传」）。 */
        int lastPhasePx = Integer.MIN_VALUE;
        long lastUse;
    }

    /** 每个键上一次重绘的时间（毫秒）—— 与 Entry 解耦，贴图被重建也不会丢。 */
    private static final java.util.Map<String, Long> PAINT_AT = new java.util.HashMap<>();

    /** 这个键是否到了可以重绘的时间（护栏：内容再抖也不会每帧重画整屏）。 */
    static boolean mayPaint(final String key, final long intervalMs) {
        final long now = System.currentTimeMillis();
        final Long last = PAINT_AT.get(key);
        if (last != null && now - last < intervalMs) {
            return false;
        }
        if (PAINT_AT.size() > 256) {
            PAINT_AT.clear();
        }
        PAINT_AT.put(key, now);
        return true;
    }

    /**
     * 取（或新建）这个键对应的动态贴图。尺寸变了就重建。
     *
     * @return null = 这次拿不到（不在客户端线程 / GL 没就绪），调用方直接跳过绘制
     */
    static Entry acquire(final String key, final int width, final int height) {
        final long now = System.currentTimeMillis();
        final Entry existing = ENTRIES.get(key);
        if (existing != null && existing.width == width && existing.height == height
                && stillRegistered(existing)) {
            existing.lastUse = now;
            return existing;
        }
        if (existing != null) {
            release(key);
        }
        try {
            final NativeImage image = new NativeImage(NativeImage.Format.RGBA, width, height, true);
            final NativeImageBackedTexture texture = new NativeImageBackedTexture(image);
            final Identifier id = MinecraftClient.getInstance().getTextureManager()
                    .registerDynamicTexture("psd_lcd_" + key.replaceAll("[^A-Za-z0-9_]", "_"), texture);
            final Entry entry = new Entry();
            entry.id = id;
            entry.texture = texture;
            entry.width = width;
            entry.height = height;
            entry.lastUse = now;
            ENTRIES.put(key, entry);
            return entry;
        } catch (final Throwable t) {
            if (!warned) {
                warned = true;
                LteLog.LOGGER.warn("[lte] psd lcd: cannot create dynamic texture", t);
            }
            return null;
        }
    }

    /**
     * 把位图刷进贴图并上传。只写和上一帧不同的像素 —— 静止画面（只换了分钟数字）
     * 每次只有几千个像素要写。
     */
    static void upload(final Entry entry, final BufferedImage image) {
        if (entry == null || image == null || entry.texture == null) {
            return;
        }
        final NativeImage target = entry.texture.getImage();
        if (target == null || target.getWidth() != image.getWidth()
                || target.getHeight() != image.getHeight()) {
            return;
        }
        final int w = image.getWidth();
        final int h = image.getHeight();
        final int[] pixels = argbPixels(image);
        final int[] old = entry.lastPixels;
        // 脏矩形：只把变化的像素写进贴图。以前是全图两次 getRGB + 最多 29 万次 setColor，
        // 一次上传 50ms 左右，站在屏前面每帧一次就把帧率打到个位数。
        int minX = w;
        int minY = h;
        int maxX = -1;
        int maxY = -1;
        if (old == null || old.length != pixels.length) {
            minX = 0;
            minY = 0;
            maxX = w - 1;
            maxY = h - 1;
        } else {
            for (int y = 0; y < h; y++) {
                final int row = y * w;
                for (int x = 0; x < w; x++) {
                    if (pixels[row + x] == old[row + x]) {
                        continue;
                    }
                    if (x < minX) {
                        minX = x;
                    }
                    if (x > maxX) {
                        maxX = x;
                    }
                    if (y < minY) {
                        minY = y;
                    }
                    maxY = y;
                }
            }
        }
        if (maxX >= minX) {
            for (int y = minY; y <= maxY; y++) {
                final int row = y * w;
                for (int x = minX; x <= maxX; x++) {
                    final int argb = pixels[row + x];
                    // NativeImage 的 RGBA 是字节序 R,G,B,A → 小端整数正好是 ABGR
                    target.setColor(x, y, ((argb & 0xFF00FF00)) | ((argb & 0xFF) << 16) | ((argb >> 16) & 0xFF));
                }
            }
            entry.texture.upload();
        }
        entry.lastPixels = pixels;
    }

    // PsdLcdPainter 每次返回一张新图，移交后不再修改。只保留其像素数组供下次比较。
    private static int[] argbPixels(BufferedImage image) {
        final int w = image.getWidth(), h = image.getHeight();
        final var raster = image.getRaster();
        if (image.getType() == BufferedImage.TYPE_INT_ARGB && raster.getParent() == null
                && raster.getSampleModelTranslateX() == 0 && raster.getSampleModelTranslateY() == 0
                && raster.getSampleModel() instanceof SinglePixelPackedSampleModel layout
                && layout.getScanlineStride() == w
                && raster.getDataBuffer() instanceof DataBufferInt buffer && buffer.getOffset() == 0) {
            final int[] data = buffer.getData();
            if (data.length == w * h) return data;
        }
        return image.getRGB(0, 0, w, h, null, 0, w);
    }

    /**
     * 这张贴图还挂在 TextureManager 上吗？F3+T 重新加载资源时管理器会把动态贴图一起关掉，
     * 那时旧的 GL id 已经失效，必须重建，否则整块屏变成「找不到贴图」的紫色。
     */
    private static boolean stillRegistered(final Entry entry) {
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            return client != null && client.getTextureManager().getTexture(entry.id) == entry.texture;
        } catch (final Throwable ignored) {
            return false;
        }
    }

    /**
     * 内容变了（换了广告 / 换了标语）：滚动小贴图必须重画一次。
     *
     * <p>为什么需要它：小贴图平时靠「相位像素变了」才重画，换了标语但相位恰好没变
     * （例如都停在 phase≈0）时就会继续显示上一句。
     */
    static void invalidateTicker(final String key) {
        final Entry entry = ENTRIES.get(key + "|ticker");
        if (entry != null) {
            entry.lastPhasePx = Integer.MIN_VALUE;
        }
    }

    /** 回收长时间没人用的贴图（每帧调一次也没关系，很便宜）。 */
    public static void sweep() {
        if (ENTRIES.isEmpty()) {
            return;
        }
        final long now = System.currentTimeMillis();
        final Iterator<Map.Entry<String, Entry>> it = ENTRIES.entrySet().iterator();
        while (it.hasNext()) {
            final Entry entry = it.next().getValue();
            if (now - entry.lastUse > TTL_MS) {
                it.remove();
                destroy(entry);
            }
        }
    }

    /** 注销一条（尺寸变了 / 超时）。 */
    private static void release(final String key) {
        final Entry entry = ENTRIES.remove(key);
        if (entry != null) {
            destroy(entry);
        }
    }

    private static void destroy(final Entry entry) {
        try {
            if (entry.id != null && MinecraftClient.getInstance() != null) {
                MinecraftClient.getInstance().getTextureManager().destroyTexture(entry.id);
            }
        } catch (final Throwable ignored) {
            // 客户端已经在关：GL 上下文没了，交给进程回收。
        }
    }

    /** 断线 / 切世界时清干净（渲染器在客户端初始化时挂一次）。 */
    public static void clear() {
        for (final Entry entry : ENTRIES.values()) {
            destroy(entry);
        }
        ENTRIES.clear();
        PAINT_AT.clear();
    }
}
