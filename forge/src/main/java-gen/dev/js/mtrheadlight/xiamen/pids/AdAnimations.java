package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.NativeImage.Format;
import dev.js.mtrheadlight.LteLog;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;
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

public final class AdAnimations {
   private static final int MAX_FRAMES = 4000;
   private static final long MAX_PIXELS = 96000000L;
   private static final int MAX_ANIMATIONS = 32;
   private static final int DEFAULT_DELAY_CS = 10;
   private static final String NAMESPACE = "mtrlte";
   private static final Map<ResourceLocation, AdAnimations.Animation> CACHE = new HashMap();
   private static final Set<ResourceLocation> PENDING = new HashSet();
   private static final Map<ResourceLocation, AdAnimations.Decoded> DECODED = new HashMap();
   private static final Set<ResourceLocation> WARNED = new HashSet();
   private static int generation = 0;
   private static final ExecutorService DECODER = Executors.newSingleThreadExecutor((runnable) -> {
      Thread thread = new Thread(runnable, "LteAdGif");
      thread.setDaemon(true);
      return thread;
   });

   private AdAnimations() {
   }

   public static ResourceLocation frameOf(ResourceLocation image, long nowMs) {
      if (image == null) {
         return null;
      } else {
         synchronized(CACHE) {
            AdAnimations.Animation animation = (AdAnimations.Animation)CACHE.get(image);
            if (animation == null) {
               requestDecodeLocked(image);
               return image;
            } else {
               if (animation.state == AdAnimations.Animation.State.DECODING) {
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

   public static long durationMs(ResourceLocation image) {
      if (image == null) {
         return 0L;
      } else {
         synchronized(CACHE) {
            AdAnimations.Animation animation = (AdAnimations.Animation)CACHE.get(image);
            return animation != null && animation.state == AdAnimations.Animation.State.READY ? animation.totalMs : 0L;
         }
      }
   }

   public static void clear() {
      synchronized(CACHE) {
         clearLocked();
      }
   }

   private static void requestDecodeLocked(ResourceLocation image) {
      if (!PENDING.contains(image)) {
         if (CACHE.size() >= 32) {
            clearLocked();
         }

         PENDING.add(image);
         CACHE.put(image, AdAnimations.Animation.DECODING);
         int gen = generation;

         try {
            DECODER.execute(() -> decodeAsync(image, gen));
         } catch (Throwable var3) {
            PENDING.remove(image);
            CACHE.put(image, AdAnimations.Animation.STATIC);
            warnOnce(image, var3);
         }

      }
   }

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

      synchronized(CACHE) {
         if (gen != generation) {
            if (decoded != null) {
               decoded.close();
            }

         } else {
            PENDING.remove(image);
            if (decoded != null) {
               DECODED.put(image, decoded);
            } else {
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

      for(AdAnimations.Animation animation : CACHE.values()) {
         animation.destroy();
      }

      CACHE.clear();

      for(AdAnimations.Decoded decoded : DECODED.values()) {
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

   private static AdAnimations.Decoded load(ResourceLocation image) throws IOException {
      Minecraft client = Minecraft.getInstance();
      if (client == null) {
         return null;
      } else {
         Optional<Resource> resource = client.getResourceManager().getResource(image);
         if (resource.isEmpty()) {
            return null;
         } else {
            InputStream raw = ((Resource)resource.get()).open();

            byte[] bytes;
            try {
               bytes = raw.readAllBytes();
            } catch (Throwable var8) {
               if (raw != null) {
                  try {
                     raw.close();
                  } catch (Throwable var7) {
                     var8.addSuppressed(var7);
                  }
               }

               throw var8;
            }

            if (raw != null) {
               raw.close();
            }

            return bytes.length >= 4 && bytes[0] == 71 && bytes[1] == 73 && bytes[2] == 70 && bytes[3] == 56 ? decode(bytes) : null;
         }
      }
   }

   private static AdAnimations.Decoded decode(byte[] data) throws IOException {
      ImageReader reader = null;
      ImageInputStream iis = null;

      int count;
      try {
         Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
         if (readers.hasNext()) {
            reader = (ImageReader)readers.next();
            iis = new MemoryCacheImageInputStream(new ByteArrayInputStream(data));
            reader.setInput(iis, false);

            try {
               count = reader.getNumImages(true);
            } catch (IOException var21) {
               return null;
            }

            if (count <= 1) {
               return null;
            }

            if (count > 4000) {
               throw new AdAnimations.TooBig("too many frames (" + count + " > 4000)");
            }

            int[] canvasSize = canvasSizeOf(reader);
            int screenW = canvasSize[0];
            int screenH = canvasSize[1];
            if (screenW > 0 && screenH > 0) {
               return compose(reader, count, screenW, screenH);
            }

            return null;
         }

         return null;
      } finally {
         if (iis != null) {
            try {
               iis.close();
            } catch (IOException var20) {
            }
         }

         if (reader != null) {
            reader.dispose();
         }

      }
   }

   private static int[] canvasSizeOf(ImageReader reader) {
      try {
         IIOMetadata meta = reader.getStreamMetadata();
         if (meta != null) {
            Node root = meta.getAsTree(meta.getNativeMetadataFormatName());

            for(Node child = root.getFirstChild(); child != null; child = child.getNextSibling()) {
               if ("LogicalScreenDescriptor".equals(child.getNodeName())) {
                  Node w = child.getAttributes().getNamedItem("logicalScreenWidth");
                  Node h = child.getAttributes().getNamedItem("logicalScreenHeight");
                  if (w != null && h != null) {
                     return new int[]{Math.max(1, Integer.parseInt(w.getNodeValue())), Math.max(1, Integer.parseInt(h.getNodeValue()))};
                  }
               }
            }
         }
      } catch (Throwable var7) {
      }

      try {
         return new int[]{reader.getWidth(0), reader.getHeight(0)};
      } catch (Throwable var6) {
         return new int[]{0, 0};
      }
   }

   private static AdAnimations.Decoded compose(ImageReader reader, int count, int screenW, int screenH) throws IOException {
      int[] delaysMs = new int[count];
      long budget = 96000000L;
      double fit = 9.6E7D / (double)Math.max(1L, (long)screenW * (long)screenH * (long)count);
      double scale = fit >= 1.0D ? 1.0D : Math.sqrt(fit);
      List<BufferedImage> images = new ArrayList(count);
      BufferedImage canvas = new BufferedImage(screenW, screenH, 2);
      BufferedImage savedBefore = null;
      AdAnimations.FrameMeta previous = null;
      long totalMs = 0L;

      for(int i = 0; i < count; ++i) {
         AdAnimations.FrameMeta meta;
         try {
            meta = metaOf(reader.getImageMetadata(i), screenW, screenH);
         } catch (Throwable var25) {
            meta = AdAnimations.FrameMeta.fallback(screenW, screenH);
         }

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
               g.drawImage(patch, meta.x, meta.y, (ImageObserver)null);
            } finally {
               g.dispose();
            }
         }

         images.add(scale >= 0.999D ? copyOf(canvas) : scaled(canvas, scale));
         delaysMs[i] = Math.max(1, meta.delayCs) * 10;
         totalMs += (long)delaysMs[i];
         previous = meta;
      }

      return new AdAnimations.Decoded((BufferedImage[])images.toArray(new BufferedImage[0]), delaysMs, totalMs, toNativeImage((BufferedImage)images.get(0)));
   }

   private static BufferedImage scaled(BufferedImage source, double scale) {
      int w = Math.max(1, (int)Math.round((double)source.getWidth() * scale));
      int h = Math.max(1, (int)Math.round((double)source.getHeight() * scale));
      BufferedImage out = new BufferedImage(w, h, 2);
      Graphics2D g = out.createGraphics();

      try {
         g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
         g.drawImage(source, 0, 0, w, h, (ImageObserver)null);
      } finally {
         g.dispose();
      }

      return out;
   }

   private static NativeImage toNativeImage(BufferedImage source) {
      int w = source.getWidth();
      int h = source.getHeight();
      NativeImage image = new NativeImage(Format.RGBA, w, h, true);

      try {
         int[] pixels = source.getRGB(0, 0, w, h, (int[])null, 0, w);

         for(int y = 0; y < h; ++y) {
            int row = y * w;

            for(int x = 0; x < w; ++x) {
               int argb = pixels[row + x];
               image.setPixelRGBA(x, y, argb & -16711936 | (argb & 255) << 16 | argb >> 16 & 255);
            }
         }

         return image;
      } catch (Throwable var9) {
         image.close();
         throw var9;
      }
   }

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
            LteLog.LOGGER.info("[lte] ad gif: {} frames={} {}x{} total={}ms", new Object[]{image, decoded.frames.length, first.getWidth(), first.getHeight(), decoded.totalMs});
            return new AdAnimations.Animation(AdAnimations.Animation.State.READY, id, texture, decoded.frames, decoded.delaysMs, decoded.totalMs);
         } catch (Throwable var9) {
            try {
               textures.release(id);
            } catch (Throwable var8) {
            }

            decoded.close();
            warnOnce(image, var9);
            return null;
         }
      }
   }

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
      BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), 2);
      Graphics2D g = copy.createGraphics();

      try {
         g.setComposite(AlphaComposite.Src);
         g.drawImage(source, 0, 0, (ImageObserver)null);
      } finally {
         g.dispose();
      }

      return copy;
   }

   private static AdAnimations.FrameMeta metaOf(IIOMetadata metadata, int screenW, int screenH) {
      if (metadata == null) {
         return AdAnimations.FrameMeta.fallback(screenW, screenH);
      } else {
         int x = 0;
         int y = 0;
         int w = screenW;
         int h = screenH;
         int delayCs = 10;
         int disposal = 0;

         try {
            Node root = metadata.getAsTree("javax_imageio_gif_image_1.0");

            for(Node node = root.getFirstChild(); node != null; node = node.getNextSibling()) {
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
         } catch (Throwable var14) {
         }

         return new AdAnimations.FrameMeta(x, y, w, h, delayCs <= 0 ? 10 : delayCs, disposal);
      }
   }

   private static int intAttr(NamedNodeMap attributes, String name, int fallback) {
      try {
         Node node = attributes.getNamedItem(name);
         return node != null && node.getNodeValue() != null ? Integer.parseInt(node.getNodeValue().trim()) : fallback;
      } catch (Throwable var4) {
         return fallback;
      }
   }

   private static final class Animation {
      static final AdAnimations.Animation STATIC = new AdAnimations.Animation(AdAnimations.Animation.State.STATIC, (ResourceLocation)null, (DynamicTexture)null, (BufferedImage[])null, (int[])null, 0L);
      static final AdAnimations.Animation DECODING = new AdAnimations.Animation(AdAnimations.Animation.State.DECODING, (ResourceLocation)null, (DynamicTexture)null, (BufferedImage[])null, (int[])null, 0L);
      final AdAnimations.Animation.State state;
      final ResourceLocation id;
      final DynamicTexture texture;
      final BufferedImage[] frames;
      final int[] delaysMs;
      final long totalMs;
      private int shown = -1;

      Animation(AdAnimations.Animation.State state, ResourceLocation id, DynamicTexture texture, BufferedImage[] frames, int[] delaysMs, long totalMs) {
         this.state = state;
         this.id = id;
         this.texture = texture;
         this.frames = frames;
         this.delaysMs = delaysMs;
         this.totalMs = totalMs;
      }

      ResourceLocation frameAt(long elapsedMs) {
         if (this.id != null && this.frames != null && this.frames.length != 0) {
            if (this.frames.length != 1 && this.totalMs > 0L) {
               long t = Math.floorMod(elapsedMs, this.totalMs);
               int index = this.frames.length - 1;

               for(int i = 0; i < this.frames.length; ++i) {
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
            } else {
               return this.id;
            }
         } else {
            return null;
         }
      }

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

            for(int y = 0; y < h; ++y) {
               int row = y * w;

               for(int x = 0; x < w; ++x) {
                  int argb = pixels[row + x];
                  target.setPixelRGBA(x, y, argb & -16711936 | (argb & 255) << 16 | argb >> 16 & 255);
               }
            }

            this.texture.upload();
         } catch (Throwable var11) {
            AdAnimations.warnOnce(this.id, var11);
         }

      }

      void destroy() {
         if (this.id != null) {
            Minecraft client = Minecraft.getInstance();
            if (client != null) {
               try {
                  client.getTextureManager().release(this.id);
               } catch (Throwable var3) {
               }

            }
         }
      }

      static enum State {
         STATIC,
         DECODING,
         READY;
      }
   }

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

      void close() {
         try {
            this.first.close();
         } catch (Throwable var2) {
         }

      }
   }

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
            String var1 = value.trim();
            byte var10000;
            switch(var1) {
            case "restoreToBackgroundColor":
               var10000 = 1;
               break;
            case "restoreToPrevious":
               var10000 = 2;
               break;
            default:
               var10000 = 0;
            }

            return var10000;
         }
      }
   }

   private static final class TooBig extends RuntimeException {
      TooBig(String why) {
         super(why, (Throwable)null, false, false);
      }
   }
}
