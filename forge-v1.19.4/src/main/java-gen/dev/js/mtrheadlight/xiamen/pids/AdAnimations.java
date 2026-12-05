// 广告 GIF 动画（Forge 1.19.4 / mojmap）：把资源包里的一张广告图拆成若干帧动态贴图，按帧延迟轮播。
//
// PIDS 与 PSD-LCD 共用：两者都只问「这一时刻该用哪张贴图 id」——
//   · 不是 GIF / 读不到 / 只有一帧 → 原样返回传入的 id（静态图行为完全不变）；
//   · 是 GIF → 返回该时刻那一帧的动态贴图 id。
// 这样调用方只需要把 MoreRenderLayers.getLight(image, false) 换成
// getLight(frameOf(image, now), false)，几何、亮度、渲染层全都不动。
//
// <h2>三态 + 解码线程（不要把渲染线程卡在 ImageIO 上）</h2>
// 362 帧 688×386 的 GIF 光解码 + 合成就要几秒；以前是首次 frameOf 在渲染线程上做完，
// 于是「进存档 / 第一次转到这条广告」会卡一下。现在：
//   STATIC（负缓存）/ DECODING（已丢给 LteAdGif 单线程 daemon）/ READY（贴图已建好）。
// 后台线程只做「读字节 + ImageIO 逐帧解码 + 合成 + 第一帧转 NativeImage」，不碰 GL；
// 结果放进 DECODED，由渲染线程在下一次 frameOf 里取走，建 DynamicTexture +
// TextureManager#register（GL 只能在渲染线程），然后切 READY。
// 只解一次：PENDING 挡住同一张图的重复提交。
// clear()（资源重载 / 断线）自增 generation：旧任务回来发现代数不对就 close() 掉，绝不上屏。
//
// 缓存上限（防止玩家塞一个几千帧的 GIF 把显存打爆）：
//   · 单个动画 ≤ MAX_FRAMES 帧、像素总量按 MAX_PIXELS 等比缩一档；
//   · 整表最多 32 个动画，超了整表清空（贴图一起注销）。
// 全部状态由 synchronized(CACHE) 保护；任何异常都回落到静态图，且只 warn 一行。
package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.platform.NativeImage;
import dev.js.mtrheadlight.LteLog;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/** 广告 GIF 的帧贴图缓存（PIDS + PSD-LCD 共用）。 */
public final class AdAnimations {

   /** 单个动画最多多少帧（只做兜底：内存由像素预算控制）。 */
   private static final int MAX_FRAMES = 4000;
   /** 单个动画最多多少像素（宽 × 高 × 帧数）。 */
   private static final long MAX_PIXELS = 96000000L;
   /** 整表最多多少个动画（含「不是 GIF」的负缓存）。 */
   private static final int MAX_ANIMATIONS = 32;
   /** 读不到 delayTime 时按 1/10 秒算（GIF delayTime 的单位是 1/100 秒）。 */
   private static final int DEFAULT_DELAY_CS = 10;
   /** 帧贴图的命名空间（和广告图同一套，资源包也认）。 */
   private static final String NAMESPACE = "mtrlte";

   /** 每个图片 id 的当前状态（STATIC / DECODING / READY），全部受 CACHE 锁保护。 */
   private static final Map<ResourceLocation, AdAnimations.Animation> CACHE = new HashMap();

   /** 已经提交给后台线程、还没回结果的图片 id（挡重复提交）。 */
   private static final Set<ResourceLocation> PENDING = new HashSet();

   /** 后台解码完、等渲染线程建贴图的结果（只有渲染线程会消费）。 */
   private static final Map<ResourceLocation, AdAnimations.Decoded> DECODED = new HashMap();

   /** 已经 warn 过的图片 id（解码失败时只打一行，别每帧刷屏）。 */
   private static final Set<ResourceLocation> WARNED = new HashSet();

   /** 资源重载代数：clear() 自增，旧解码任务据此丢弃结果。 */
   private static int generation;

   /** 解码线程：单线程、daemon —— 一帧一帧解，不抢渲染线程的 CPU。 */
   private static final ExecutorService DECODER = Executors.newSingleThreadExecutor((runnable) -> {
      Thread thread = new Thread(runnable, "LteAdGif");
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
    * @param nowMs 当前时间（System.currentTimeMillis()）
    * @return 非 GIF / 解码中 / 解码失败 / 单帧 → 原样返回 image；GIF 就绪 → 该时刻的帧贴图 id
    */
   public static ResourceLocation frameOf(ResourceLocation image, long nowMs) {
      if (image == null) {
         return null;
      } else {
         synchronized (CACHE) {
            AdAnimations.Animation animation = (AdAnimations.Animation)CACHE.get(image);
            if (animation == null) {
               // 首帧：只登记 + 丢后台任务，本次照样画静态图，不做任何解码。
               requestDecodeLocked(image);
               return image;
            } else {
               if (animation.state == AdAnimations.Animation.State.DECODING) {
                  // 后台可能已经回来了：这次调用顺手把贴图建好（渲染线程），不过就继续等。
                  animation = promoteLocked(image);
                  if (animation.state != AdAnimations.Animation.State.READY) {
                     return image;
                  }
               }

               return animation.state != AdAnimations.Animation.State.READY ? image : animation.frameAt(nowMs);
            }
         }
      }
   }

   /**
    * 这张图的动画总时长（毫秒）。
    *
    * <p>0 = 静态图 / 解码失败 / 单帧 / <b>还在解码</b> —— 调用方据此决定「一轮停多久」。
    * 本方法<b>不会</b>触发解码。
    */
   public static long durationMs(ResourceLocation image) {
      if (image == null) {
         return 0L;
      } else {
         synchronized (CACHE) {
            AdAnimations.Animation animation = (AdAnimations.Animation)CACHE.get(image);
            return animation != null && animation.state == AdAnimations.Animation.State.READY ? animation.totalMs : 0L;
         }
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
   private static void requestDecodeLocked(ResourceLocation image) {
      if (!PENDING.contains(image)) {
         if (CACHE.size() >= MAX_ANIMATIONS) {
            clearLocked();
         }

         PENDING.add(image);
         CACHE.put(image, AdAnimations.Animation.DECODING);
         int gen = generation;

         try {
            DECODER.execute(() -> decodeAsync(image, gen));
         } catch (Throwable var4) {
            // 线程池已经关了（客户端在退出）：退回静态图，别把异常漏出去。
            PENDING.remove(image);
            CACHE.put(image, AdAnimations.Animation.STATIC);
            warnOnce(image, var4);
         }
      }
   }

   /** 后台线程：读资源 + 解码 + 合成，结果交给渲染线程（绝不在这里碰 GL）。 */
   private static void decodeAsync(ResourceLocation image, int gen) {
      AdAnimations.Decoded decoded = null;
      Throwable error = null;
      String limit = null;

      try {
         decoded = load(image);
      } catch (AdAnimations.TooBig var8) {
         limit = var8.getMessage();
      } catch (Throwable var9) {
         error = var9;
      }

      synchronized (CACHE) {
         if (gen != generation) {
            // 期间资源重载过：这份结果是旧资源的，直接扔掉（NativeImage 得自己关）。
            if (decoded != null) {
               decoded.close();
            }
         } else {
            PENDING.remove(image);
            if (decoded != null) {
               DECODED.put(image, decoded);
            } else {
               // 不是 GIF / 单帧 / 超限 / 解码失败：负缓存，之后一律按静态图。
               if (error != null) {
                  warnOnce(image, error);
               } else if (limit != null) {
                  warnLimit(image, limit);
               }

               CACHE.put(image, AdAnimations.Animation.STATIC);
            }
         }
      }
   }

   /**
    * 渲染线程：把后台已经解好的结果变成一张动态贴图。
    *
    * @return 当前状态（还没回来 = DECODING；成功 = READY；建贴图失败 = STATIC）
    */
   private static AdAnimations.Animation promoteLocked(ResourceLocation image) {
      AdAnimations.Decoded decoded = (AdAnimations.Decoded)DECODED.remove(image);
      if (decoded == null) {
         AdAnimations.Animation animation = (AdAnimations.Animation)CACHE.get(image);
         return animation == null ? AdAnimations.Animation.STATIC : animation;
      } else {
         PENDING.remove(image);
         AdAnimations.Animation ready = register(image, decoded);
         AdAnimations.Animation result = ready == null ? AdAnimations.Animation.STATIC : ready;
         CACHE.put(image, result);
         return result;
      }
   }

   private static void clearLocked() {
      ++generation;

      for (AdAnimations.Animation animation : CACHE.values()) {
         animation.destroy();
      }

      CACHE.clear();

      for (AdAnimations.Decoded decoded : DECODED.values()) {
         decoded.close();
      }

      DECODED.clear();
      PENDING.clear();
      WARNED.clear();
   }

   private static void warnOnce(ResourceLocation image, Throwable t) {
      if (WARNED.add(image)) {
         LteLog.LOGGER.warn("[lte] ad gif: cannot decode {}, keeping the static image", image, t);
      }
   }

   private static void warnLimit(ResourceLocation image, String why) {
      if (WARNED.add(image)) {
         LteLog.LOGGER.warn("[lte] ad gif: {} is {}, keeping the static image", image, why);
      }
   }

   // ------------------------------------------------------------------ 读取 / 解码（后台线程）

   /**
    * 读资源并解码（<b>后台线程</b>：这里会读 13~44MB 的字节并逐帧解码，绝不能放渲染线程）。
    *
    * @return null = 不是 GIF（负缓存）；正常返回 = 帧表
    * @throws AdAnimations.TooBig 超过帧数上限
    */
   private static AdAnimations.Decoded load(ResourceLocation image) throws IOException {
      Minecraft client = Minecraft.getInstance();
      if (client == null) {
         return null;
      }

      Optional<Resource> resource = client.getResourceManager().getResource(image);
      if (!resource.isPresent()) {
         return null;
      }

      byte[] bytes;
      try (InputStream raw = resource.get().open()) {
         bytes = readAllBytes(raw);
      }

      // 先看前 4 字节：不是 GIF8 就原样交给原来的静态贴图路径，绝不多读。
      if (bytes.length >= 4 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8') {
         return decode(bytes);
      } else {
         return null;
      }
   }

   private static byte[] readAllBytes(InputStream in) throws IOException {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(Math.max(8192, in.available()));
      byte[] buffer = new byte[8192];
      int read;
      while ((read = in.read(buffer)) >= 0) {
         out.write(buffer, 0, read);
      }
      return out.toByteArray();
   }

   private static AdAnimations.Decoded decode(byte[] data) throws IOException {
      ImageReader reader = null;
      ImageInputStream iis = null;

      try {
         Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
         if (!readers.hasNext()) {
            return null;
         }

         reader = (ImageReader)readers.next();
         // **必须**是内存流：资源包里的字节来自 zip 流，不可回读；直接 createImageInputStream
         // 传进去时 GIF 读取器 seek 失败，结果是「一帧都读不出」→ 回落静态图。
         iis = new MemoryCacheImageInputStream(new ByteArrayInputStream(data));
         reader.setInput(iis, false);
         int count;
         try {
            count = reader.getNumImages(true);
         } catch (IOException var26) {
            return null;
         }

         if (count <= 1) {
            return null;
         } else if (count > MAX_FRAMES) {
            throw new AdAnimations.TooBig("too many frames (" + count + " > " + MAX_FRAMES + ")");
         } else {
            // 画布尺寸取逻辑屏幕描述符（帧可能只是补丁，尺寸比画布小）
            int[] canvasSize = canvasSizeOf(reader);
            int screenW = canvasSize[0];
            int screenH = canvasSize[1];
            return screenW > 0 && screenH > 0 ? compose(reader, count, screenW, screenH) : null;
         }
      } finally {
         if (iis != null) {
            try {
               iis.close();
            } catch (IOException var25) {
               // 关不掉不影响已解码的帧。
            }
         }

         if (reader != null) {
            reader.dispose();
         }
      }
   }

   /** 画布尺寸：先读 GIF 的逻辑屏幕描述符，读不到再退回第一帧尺寸。 */
   private static int[] canvasSizeOf(ImageReader reader) {
      try {
         IIOMetadata meta = reader.getStreamMetadata();
         if (meta != null) {
            Node root = meta.getAsTree(meta.getNativeMetadataFormatName());

            for (Node child = root.getFirstChild(); child != null; child = child.getNextSibling()) {
               if ("LogicalScreenDescriptor".equals(child.getNodeName())) {
                  Node w = child.getAttributes().getNamedItem("logicalScreenWidth");
                  Node h = child.getAttributes().getNamedItem("logicalScreenHeight");
                  if (w != null && h != null) {
                     return new int[]{
                             Math.max(1, Integer.parseInt(w.getNodeValue())),
                             Math.max(1, Integer.parseInt(h.getNodeValue()))};
                  }
               }
            }
         }
      } catch (Throwable var9) {
         // 元数据格式不认识：下面退回帧尺寸
      }

      try {
         return new int[]{reader.getWidth(0), reader.getHeight(0)};
      } catch (Throwable var8) {
         return new int[]{0, 0};
      }
   }

   /**
    * 逐帧解码并**自己合成**成整屏画面（照 GIF 的 disposal / 帧偏移规则）。
    *
    * <p>reader.read(i) 返回的往往只是这一帧的「补丁」（宽高 / 偏移都在 ImageDescriptor 里，
    * 透明像素表示「沿用上一帧」）。直接拿补丁当整帧会出现「只有一小块在动、其余变黑」。
    * 所以这里维护一张画布，按 graphic control 的 disposal 处理
    * none / restoreToBackgroundColor / restoreToPrevious 三种情况，再整屏转 NativeImage。
    */
   private static AdAnimations.Decoded compose(ImageReader reader, int count, int screenW, int screenH) throws IOException {
      int[] delaysMs = new int[count];
      // 帧数多 / 尺寸大的 GIF（例如 362 帧 512²）先按像素预算缩一档再转贴图，
      // 否则光帧贴图就要几百 MB。缩放只在超预算时发生，小图完全不受影响。
      long budget = MAX_PIXELS;
      double fit = (double)budget / (double)Math.max(1L, (long)screenW * (long)screenH * (long)count);
      double scale = fit >= 1.0 ? 1.0 : Math.sqrt(fit);
      List<BufferedImage> images = new ArrayList(count);
      BufferedImage canvas = new BufferedImage(screenW, screenH, BufferedImage.TYPE_INT_ARGB);
      BufferedImage savedBefore = null;
      AdAnimations.FrameMeta previous = null;
      long totalMs = 0L;

      for (int i = 0; i < count; ++i) {
         AdAnimations.FrameMeta meta;
         try {
            meta = metaOf(reader.getImageMetadata(i), screenW, screenH);
         } catch (Throwable var27) {
            // 元数据读不到：按「整屏、默认 100ms、不特殊处理」画。
            meta = AdAnimations.FrameMeta.fallback(screenW, screenH);
         }

         // 上一帧的 disposal 在画这一帧之前生效。
         if (previous != null) {
            if (previous.disposal == 1) {
               clearRect(canvas, previous);
            } else if (previous.disposal == 2 && savedBefore != null) {
               canvas = copyOf(savedBefore);
            }
         }

         savedBefore = meta.disposal == 2 ? copyOf(canvas) : null;
         BufferedImage patch = reader.read(i);
         if (patch != null) {
            Graphics2D g = canvas.createGraphics();

            try {
               g.drawImage(patch, meta.x, meta.y, (java.awt.image.ImageObserver)null);
            } finally {
               g.dispose();
            }
         }

         // 存一份快照（canvas 后面还会被下一帧改写）
         images.add(scale >= 0.999 ? copyOf(canvas) : scaled(canvas, scale));
         delaysMs[i] = Math.max(1, meta.delayCs) * 10;
         totalMs += (long)delaysMs[i];
         previous = meta;
      }

      // 第一帧顺手转成 NativeImage（纯堆操作、不需要 GL），渲染线程直接拿它建贴图。
      return new AdAnimations.Decoded(
              (BufferedImage[])images.toArray(new BufferedImage[0]), delaysMs, totalMs, toNativeImage((BufferedImage)images.get(0)));
   }

   /** 等比缩小一张画布（只用于超预算的大 GIF）。 */
   private static BufferedImage scaled(BufferedImage source, double scale) {
      int w = Math.max(1, (int)Math.round((double)source.getWidth() * scale));
      int h = Math.max(1, (int)Math.round((double)source.getHeight() * scale));
      BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = out.createGraphics();

      try {
         g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
         g.drawImage(source, 0, 0, w, h, (java.awt.image.ImageObserver)null);
      } finally {
         g.dispose();
      }

      return out;
   }

   /** 把整屏 BufferedImage 转成 NativeImage（ARGB → ABGR：setColor 要的是小端 RGBA）。 */
   private static NativeImage toNativeImage(BufferedImage source) {
      int w = source.getWidth();
      int h = source.getHeight();
      NativeImage image = new NativeImage(NativeImage.Format.RGBA, w, h, true);

      try {
         int[] pixels = source.getRGB(0, 0, w, h, (int[])null, 0, w);

         for (int y = 0; y < h; ++y) {
            int row = y * w;

            for (int x = 0; x < w; ++x) {
               int argb = pixels[row + x];
               // setColor：0xAABBGGRR（红在最低位）
               image.setPixelRGBA(x, y, argb & -16711936 | (argb & 255) << 16 | argb >> 16 & 255);
            }
         }

         return image;
      } catch (Throwable var9) {
         image.close();
         throw var9;
      }
   }

   // ------------------------------------------------------------------ 注册（渲染线程）

   /**
    * 注册成**一张**动态贴图（所有帧共用一个 id，换帧时只重传这一张）。
    *
    * <p>362 帧 × 512² 如果每帧一张贴图就是 376MB 显存；共用一张只有一帧的显存，
    * 帧数据留在堆里（BufferedImage）。
    *
    * <p><b>只能在渲染线程调</b>：TextureManager#register 会做 GL 上传。
    */
   private static AdAnimations.Animation register(ResourceLocation image, AdAnimations.Decoded decoded) {
      Minecraft client = Minecraft.getInstance();
      if (client == null) {
         decoded.close();
         return null;
      } else {
         TextureManager textures = client.getTextureManager();
         String hash = Integer.toHexString(image.toString().hashCode());
         ResourceLocation id = new ResourceLocation("mtrlte", "ad_gif/" + hash);

         try {
            NativeImage first = decoded.first;
            DynamicTexture texture = new DynamicTexture(first);
            textures.register(id, texture);
            // 解码是在后台线程做的，这一行是「真的上屏了」的那一步：只在渲染线程打一次。
            LteLog.LOGGER.info("[lte] ad gif: {} frames={} {}x{} total={}ms",
                    new Object[]{image, decoded.frames.length, first.getWidth(), first.getHeight(), decoded.totalMs});
            return new AdAnimations.Animation(AdAnimations.Animation.State.READY, id, texture,
                    decoded.frames, decoded.delaysMs, decoded.totalMs);
         } catch (Throwable var7) {
            try {
               textures.release(id);
            } catch (Throwable var6) {
               // 已经关掉的贴图再关一次也没关系。
            }

            decoded.close();
            warnOnce(image, var7);
            return null;
         }
      }
   }

   // ------------------------------------------------------------------ 帧元数据

   private static void clearRect(BufferedImage canvas, AdAnimations.FrameMeta meta) {
      Graphics2D g = canvas.createGraphics();

      try {
         g.setComposite(AlphaComposite.Clear);
         g.fillRect(meta.x, meta.y, Math.max(1, meta.w), Math.max(1, meta.h));
      } finally {
         g.dispose();
      }
   }

   private static BufferedImage copyOf(BufferedImage source) {
      BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = copy.createGraphics();

      try {
         g.setComposite(AlphaComposite.Src);
         g.drawImage(source, 0, 0, (java.awt.image.ImageObserver)null);
      } finally {
         g.dispose();
      }

      return copy;
   }

   /**
    * 读一帧的 ImageDescriptor（位置 / 大小）、GraphicControlExtension（delay / disposal）。
    * 任何字段缺失都用整屏 + 100ms + 不特殊处理兜底。
    */
   private static AdAnimations.FrameMeta metaOf(IIOMetadata metadata, int screenW, int screenH) {
      if (metadata == null) {
         return AdAnimations.FrameMeta.fallback(screenW, screenH);
      } else {
         int x = 0;
         int y = 0;
         int w = screenW;
         int h = screenH;
         int delayCs = DEFAULT_DELAY_CS;
         int disposal = 0;

         try {
            Node root = metadata.getAsTree("javax_imageio_gif_image_1.0");

            for (Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
               String name = node.getNodeName();
               NamedNodeMap attributes = node.getAttributes();
               if (attributes != null) {
                  if ("ImageDescriptor".equals(name)) {
                     x = intAttr(attributes, "imageLeftPosition", x);
                     y = intAttr(attributes, "imageTopPosition", y);
                     w = intAttr(attributes, "imageWidth", w);
                     h = intAttr(attributes, "imageHeight", h);
                  } else if ("GraphicControlExtension".equals(name)) {
                     delayCs = intAttr(attributes, "delayTime", delayCs);
                     Node disposalNode = attributes.getNamedItem("disposalMethod");
                     if (disposalNode != null) {
                        disposal = AdAnimations.FrameMeta.disposalOf(disposalNode.getNodeValue());
                     }
                  }
               }
            }
         } catch (Throwable var12) {
            // 元数据坏了就按上面兜底值画。
         }

         return new AdAnimations.FrameMeta(x, y, w, h, delayCs <= 0 ? DEFAULT_DELAY_CS : delayCs, disposal);
      }
   }

   private static int intAttr(NamedNodeMap attributes, String name, int fallback) {
      try {
         Node node = attributes.getNamedItem(name);
         if (node != null && node.getNodeValue() != null) {
            return Integer.parseInt(node.getNodeValue().trim());
         }
      } catch (Throwable var4) {
         // 属性不是数字：用兜底值
      }

      return fallback;
   }

   // ------------------------------------------------------------------ 数据结构

   /** 超过帧数上限：退回静态图（只 warn 一行）。 */
   private static final class TooBig extends RuntimeException {
      TooBig(String why) {
         super(why, null, false, false);
      }
   }

   /** 后台线程交出来的成品：帧表 + 每帧毫秒数 + 总时长 + 第一帧的 NativeImage。 */
   private static final class Decoded {
      final BufferedImage[] frames;
      final int[] delaysMs;
      final long totalMs;
      final NativeImage first;

      Decoded(BufferedImage[] frames, int[] delaysMs, long totalMs, NativeImage first) {
         this.frames = frames;
         this.delaysMs = delaysMs;
         this.totalMs = totalMs;
         this.first = first;
      }

      /** 结果被丢弃（资源重载 / 注册失败）时把堆外内存还回去。 */
      void close() {
         try {
            this.first.close();
         } catch (Throwable var2) {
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

      FrameMeta(int x, int y, int w, int h, int delayCs, int disposal) {
         this.x = x;
         this.y = y;
         this.w = w;
         this.h = h;
         this.delayCs = delayCs;
         this.disposal = disposal;
      }

      static AdAnimations.FrameMeta fallback(int screenW, int screenH) {
         return new AdAnimations.FrameMeta(0, 0, screenW, screenH, 10, 0);
      }

      static int disposalOf(String value) {
         if (value == null) {
            return 0;
         } else {
            String trimmed = value.trim();
            if ("restoreToBackgroundColor".equals(trimmed)) {
               return 1;
            } else {
               return "restoreToPrevious".equals(trimmed) ? 2 : 0;
            }
         }
      }
   }

   /** 一个动画的三态：STATIC（负缓存）/ DECODING（后台在解）/ READY（有帧表 + 贴图）。 */
   private static final class Animation {
      enum State {
         STATIC,
         DECODING,
         READY;
      }

      static final AdAnimations.Animation STATIC = new AdAnimations.Animation(AdAnimations.Animation.State.STATIC, null, null, null, null, 0L);
      static final AdAnimations.Animation DECODING = new AdAnimations.Animation(AdAnimations.Animation.State.DECODING, null, null, null, null, 0L);
      final AdAnimations.Animation.State state;
      final ResourceLocation id;
      final DynamicTexture texture;
      final BufferedImage[] frames;
      final int[] delaysMs;
      final long totalMs;
      private int shown = -1;

      Animation(AdAnimations.Animation.State state, ResourceLocation id, DynamicTexture texture,
                BufferedImage[] frames, int[] delaysMs, long totalMs) {
         this.state = state;
         this.id = id;
         this.texture = texture;
         this.frames = frames;
         this.delaysMs = delaysMs;
         this.totalMs = totalMs;
      }

      ResourceLocation frameAt(long elapsedMs) {
         if (this.id != null && this.frames != null && this.frames.length != 0) {
            if (this.frames.length == 1 || this.totalMs <= 0L) {
               return this.id;
            } else {
               long t = Math.floorMod(elapsedMs, this.totalMs);
               int index = this.frames.length - 1;

               for (int i = 0; i < this.frames.length; ++i) {
                  if (t < (long)this.delaysMs[i]) {
                     index = i;
                     break;
                  }

                  t -= (long)this.delaysMs[i];
               }

               if (index != this.shown) {
                  this.shown = index;
                  this.upload(index);
               }

               return this.id;
            }
         } else {
            return null;
         }
      }

      /** 把第 index 帧写进那张贴图并上传（帧尺寸一致：都来自同一个 canvas）。 */
      private void upload(int index) {
         try {
            BufferedImage frame = this.frames[index];
            NativeImage target = this.texture.getPixels();
            if (target == null) {
               return;
            }

            int w = Math.min(frame.getWidth(), target.getWidth());
            int h = Math.min(frame.getHeight(), target.getHeight());
            int[] pixels = frame.getRGB(0, 0, w, h, (int[])null, 0, w);

            for (int y = 0; y < h; ++y) {
               int row = y * w;

               for (int x = 0; x < w; ++x) {
                  int argb = pixels[row + x];
                  target.setPixelRGBA(x, y, argb & -16711936 | (argb & 255) << 16 | argb >> 16 & 255);
               }
            }

            this.texture.upload();
         } catch (Throwable var8) {
            warnOnce(this.id, var8);
         }
      }

      void destroy() {
         if (this.id != null) {
            Minecraft client = Minecraft.getInstance();
            if (client != null) {
               try {
                  client.getTextureManager().release(this.id);
               } catch (Throwable var3) {
                  // 客户端已经在关：GL 上下文没了，交给进程回收。
               }
            }
         }
      }
   }
}
