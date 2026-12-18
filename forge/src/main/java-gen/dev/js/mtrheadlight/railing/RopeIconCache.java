package dev.js.mtrheadlight.railing;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.NativeImage.Format;
import dev.js.mtrheadlight.LteLog;
import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.ImageObserver;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

public final class RopeIconCache {
   private static final String[] IMAGE_SUFFIXES = new String[]{".png", ".jpg", ".jpeg", ".gif"};
   private static final int MAX_FRAMES = 400;
   private static final int DEFAULT_DELAY_CS = 10;
   private static final int MAX_URL_DIMENSION = 4096;
   private static final long MAX_URL_PIXELS = 4194304L;
   private static final int MAX_URL_ENTRIES = 32;
   private static final Object LOCK = new Object();
   private static final Map<String, RopeIconCache.Icon> CACHE = new ConcurrentHashMap();
   private static final Map<String, Double> ASPECTS = new ConcurrentHashMap();
   private static final Map<ResourceLocation, RenderType> LAYERS = new ConcurrentHashMap();
   private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
   private static final Map<String, RopeIconCache.UrlEntry> URLS = new ConcurrentHashMap();
   private static final ExecutorService URL_POOL = Executors.newFixedThreadPool(2, (r) -> {
      Thread t = new Thread(r, "lted-rope-icon-url");
      t.setDaemon(true);
      return t;
   });
   private static volatile List<ResourceLocation> ALL_IMAGES;

   private RopeIconCache() {
   }

   public static boolean isSupported(String path) {
      if (path == null) {
         return false;
      } else {
         String lower = path.toLowerCase(Locale.ROOT);

         for(String suffix : IMAGE_SUFFIXES) {
            if (lower.endsWith(suffix)) {
               return true;
            }
         }

         return false;
      }
   }

   public static boolean isHttpUrl(String value) {
      return RopeNetImageLoader.isHttpUrl(value);
   }

   public static List<ResourceLocation> listAllImages() {
      List<ResourceLocation> cached = ALL_IMAGES;
      if (cached != null) {
         return cached;
      } else {
         List<ResourceLocation> out = new ArrayList();

         try {
            Minecraft client = Minecraft.getInstance();
            if (client != null) {
               Map<ResourceLocation, Resource> found = client.getResourceManager().listResources("", (idx) -> isSupported(idx.getPath()));

               for(ResourceLocation id : found.keySet()) {
                  if (isSupported(id.getPath())) {
                     out.add(id);
                  }
               }
            }
         } catch (Throwable var6) {
            LteLog.LOGGER.warn("[lte] rope icons: could not scan resource packs", var6);
         }

         out.sort(Comparator.comparing(ResourceLocation::toString));
         cached = Collections.unmodifiableList(out);
         ALL_IMAGES = cached;
         return cached;
      }
   }

   public static String fileName(ResourceLocation id) {
      if (id == null) {
         return "";
      } else {
         String path = id.getPath();
         int slash = path.lastIndexOf(47);
         String name = slash >= 0 ? path.substring(slash + 1) : path;
         return "minecraft".equals(id.getNamespace()) ? name : id.getNamespace() + ":" + name;
      }
   }

   public static ResourceLocation parse(String value) {
      if (value != null && !value.isBlank() && !isHttpUrl(value)) {
         try {
            return ResourceLocation.tryParse(value.trim());
         } catch (Throwable var2) {
            return null;
         }
      } else {
         return null;
      }
   }

   public static String sourceOf(RopeConfig cfg) {
      if (cfg == null) {
         return "";
      } else if (cfg.iconUrl != null && isHttpUrl(cfg.iconUrl)) {
         return cfg.iconUrl.trim();
      } else {
         return cfg.icon == null ? "" : cfg.icon.trim();
      }
   }

   public static String displayName(String source) {
      if (source != null && !source.isBlank()) {
         if (isHttpUrl(source)) {
            String s = source.trim();

            try {
               URI uri = URI.create(s);
               String host = uri.getHost() == null ? "url" : uri.getHost();
               String path = uri.getPath();
               if (path != null && !path.isEmpty()) {
                  int slash = path.lastIndexOf(47);
                  String last = slash >= 0 ? path.substring(slash + 1) : path;
                  return last.isEmpty() ? host : host + "/" + last;
               } else {
                  return host;
               }
            } catch (Throwable var7) {
               return s;
            }
         } else {
            ResourceLocation id = parse(source);
            return id == null ? source : fileName(id);
         }
      } else {
         return "";
      }
   }

   public static void requestUrl(String rawUrl) {
      if (isHttpUrl(rawUrl)) {
         String url = rawUrl.trim();
         RopeIconCache.UrlEntry existing = (RopeIconCache.UrlEntry)URLS.get(url);
         if (existing == null || existing.state == 2) {
            if (existing == null && URLS.size() >= 32) {
               URLS.entrySet().removeIf((e) -> ((RopeIconCache.UrlEntry)e.getValue()).state == 2);
               if (URLS.size() >= 32) {
                  RopeIconCache.UrlEntry rejected = new RopeIconCache.UrlEntry();
                  rejected.state = 2;
                  rejected.error = "\u7f51\u7edc\u56fe\u6570\u91cf\u5df2\u8fbe\u4e0a\u9650\uff0832\uff09";
                  URLS.put(url, rejected);
                  return;
               }
            }

            RopeIconCache.UrlEntry entry = new RopeIconCache.UrlEntry();
            URLS.put(url, entry);

            try {
               URL_POOL.execute(() -> {
                  try {
                     byte[] bytes = RopeNetImageLoader.download(url);
                     if (bytes == null || bytes.length == 0) {
                        throw new IOException("\u56fe\u5e8a\u8fd4\u56de\u7a7a\u5185\u5bb9");
                     }

                     RopeIconCache.Decoded decoded = decodeWebBytes(bytes);
                     if (decoded == null || decoded.frames == null || decoded.frames.length == 0) {
                        throw new IOException("\u65e0\u6cd5\u89e3\u7801\u56fe\u7247");
                     }

                     entry.frames = decoded.frames;
                     entry.delaysMs = decoded.delaysMs;
                     entry.state = 1;
                     LteLog.LOGGER.info("[lte] rope icon url loaded: {} frames={} {}x{}", new Object[]{displayName(url), decoded.frames.length, decoded.frames[0].getWidth(), decoded.frames[0].getHeight()});
                  } catch (Throwable var4) {
                     entry.error = var4.getMessage() != null && !var4.getMessage().isBlank() ? var4.getMessage() : var4.getClass().getSimpleName();
                     entry.state = 2;
                     LteLog.LOGGER.warn("[lte] rope icon url failed: {} ({})", displayName(url), entry.error);
                  }

               });
            } catch (Throwable var5) {
               entry.error = "\u4e0b\u8f7d\u4efb\u52a1\u65e0\u6cd5\u63d0\u4ea4";
               entry.state = 2;
            }

         }
      }
   }

   public static String statusText(String rawUrl) {
      if (!isHttpUrl(rawUrl)) {
         return "";
      } else {
         RopeIconCache.UrlEntry entry = (RopeIconCache.UrlEntry)URLS.get(rawUrl.trim());
         if (entry == null) {
            return "";
         } else if (entry.state == 0) {
            return "\u4e0b\u8f7d\u4e2d\u2026";
         } else if (entry.state == 1) {
            int frames = entry.frames == null ? 0 : entry.frames.length;
            return frames > 1 ? "\u56fe\u5e8a\u5df2\u8fde\u63a5\uff08gif " + frames + " \u5e27\uff09" : "\u56fe\u5e8a\u5df2\u8fde\u63a5\uff08\u9759\u6001\u56fe\uff09";
         } else {
            return "\u8fde\u63a5\u5931\u8d25\uff1a" + (entry.error != null && !entry.error.isBlank() ? entry.error : "\u672a\u77e5\u9519\u8bef");
         }
      }
   }

   public static boolean urlReady(String rawUrl) {
      if (!isHttpUrl(rawUrl)) {
         return false;
      } else {
         RopeIconCache.UrlEntry entry = (RopeIconCache.UrlEntry)URLS.get(rawUrl.trim());
         return entry != null && entry.state == 1;
      }
   }

   public static double pixelAspect(String source) {
      if (source != null && !source.isBlank()) {
         String key = source.trim();
         Double cached = (Double)ASPECTS.get(key);
         if (cached != null) {
            return cached;
         } else {
            double aspect = 1.0D;
            boolean finalValue = true;

            try {
               if (isHttpUrl(key)) {
                  RopeIconCache.UrlEntry entry = (RopeIconCache.UrlEntry)URLS.get(key);
                  if (entry != null && entry.state == 1 && entry.frames != null && entry.frames.length != 0) {
                     if (entry.frames[0].getWidth() > 0 && entry.frames[0].getHeight() > 0) {
                        aspect = (double)entry.frames[0].getWidth() / (double)entry.frames[0].getHeight();
                     }
                  } else {
                     finalValue = false;
                  }
               } else {
                  ResourceLocation id = parse(key);
                  if (id == null) {
                     finalValue = false;
                  } else {
                     byte[] bytes = readBytes(id);
                     if (bytes != null && bytes.length >= 4) {
                        if (isGif(bytes)) {
                           ImageReader reader = null;
                           ImageInputStream iis = null;

                           try {
                              Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
                              if (readers.hasNext()) {
                                 reader = (ImageReader)readers.next();
                                 iis = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes));
                                 reader.setInput(iis, false);
                                 int w = reader.getWidth(0);
                                 int h = reader.getHeight(0);
                                 if (w > 0 && h > 0) {
                                    aspect = (double)w / (double)h;
                                 }
                              }
                           } finally {
                              closeQuietly(iis, reader);
                           }
                        } else {
                           InputStream in = new ByteArrayInputStream(bytes);

                           try {
                              BufferedImage img = ImageIO.read(in);
                              if (img != null && img.getWidth() > 0 && img.getHeight() > 0) {
                                 aspect = (double)img.getWidth() / (double)img.getHeight();
                              }
                           } catch (Throwable var20) {
                              try {
                                 in.close();
                              } catch (Throwable var18) {
                                 var20.addSuppressed(var18);
                              }

                              throw var20;
                           }

                           in.close();
                        }
                     }
                  }
               }
            } catch (Throwable var21) {
               LteLog.LOGGER.warn("[lte] rope icons: could not read size of {}", key, var21);
            }

            if (finalValue) {
               ASPECTS.put(key, aspect);
            }

            return aspect;
         }
      } else {
         return 1.0D;
      }
   }

   public static double pixelAspect(ResourceLocation source) {
      return source == null ? 1.0D : pixelAspect(source.toString());
   }

   public static ResourceLocation frameOf(String source, long nowMs) {
      if (source != null && !source.isBlank()) {
         String key = source.trim();
         return isHttpUrl(key) ? frameOfUrl(key, nowMs) : frameOfResource(key, nowMs);
      } else {
         return null;
      }
   }

   private static ResourceLocation frameOfUrl(String url, long nowMs) {
      RopeIconCache.Icon icon = (RopeIconCache.Icon)CACHE.get(url);
      if (icon == null) {
         RopeIconCache.UrlEntry entry = (RopeIconCache.UrlEntry)URLS.get(url);
         if (entry == null) {
            requestUrl(url);
            return null;
         }

         if (entry.state != 1 || entry.frames == null || entry.frames.length == 0) {
            return null;
         }

         synchronized(LOCK) {
            icon = (RopeIconCache.Icon)CACHE.get(url);
            if (icon == null) {
               icon = registerIcon(url, entry.frames, entry.delaysMs);
               if (icon == null) {
                  return null;
               }

               CACHE.put(url, icon);
            }
         }
      }

      return icon.frameAt(nowMs);
   }

   private static ResourceLocation frameOfResource(String key, long nowMs) {
      RopeIconCache.Icon icon = (RopeIconCache.Icon)CACHE.get(key);
      if (icon == null) {
         synchronized(LOCK) {
            icon = (RopeIconCache.Icon)CACHE.get(key);
            if (icon == null) {
               if (FAILED.contains(key)) {
                  return null;
               }

               icon = loadResource(key);
               if (icon == null) {
                  FAILED.add(key);
                  return null;
               }

               CACHE.put(key, icon);
            }
         }
      }

      return icon.frameAt(nowMs);
   }

   public static RenderType layer(ResourceLocation textureId) {
      return textureId == null ? null : (RenderType)LAYERS.computeIfAbsent(textureId, (id) -> RenderType.entityCutoutNoCull(id));
   }

   public static void clear() {
      synchronized(LOCK) {
         Minecraft client = Minecraft.getInstance();

         for(RopeIconCache.Icon icon : CACHE.values()) {
            if (client == null) {
               break;
            }

            try {
               client.getTextureManager().release(icon.textureId);
            } catch (Throwable var6) {
            }
         }

         CACHE.clear();
         LAYERS.clear();
         ASPECTS.clear();
         FAILED.clear();
         ALL_IMAGES = null;
      }
   }

   private static byte[] readBytes(ResourceLocation source) throws IOException {
      Minecraft client = Minecraft.getInstance();
      if (client == null) {
         return null;
      } else {
         Optional<Resource> resource = client.getResourceManager().getResource(source);
         if (resource.isEmpty()) {
            return null;
         } else {
            InputStream raw = ((Resource)resource.get()).open();

            byte[] var4;
            try {
               var4 = raw.readAllBytes();
            } catch (Throwable var7) {
               if (raw != null) {
                  try {
                     raw.close();
                  } catch (Throwable var6) {
                     var7.addSuppressed(var6);
                  }
               }

               throw var7;
            }

            if (raw != null) {
               raw.close();
            }

            return var4;
         }
      }
   }

   private static boolean isGif(byte[] bytes) {
      return bytes.length >= 4 && bytes[0] == 71 && bytes[1] == 73 && bytes[2] == 70 && bytes[3] == 56;
   }

   private static RopeIconCache.Icon loadResource(String key) {
      try {
         ResourceLocation id = ResourceLocation.tryParse(key);
         if (id == null) {
            return null;
         } else {
            byte[] bytes = readBytes(id);
            if (bytes != null && bytes.length != 0) {
               RopeIconCache.Decoded decoded = decodeBytes(bytes);
               if (decoded != null && decoded.frames != null && decoded.frames.length != 0) {
                  RopeIconCache.Icon icon = registerIcon(key, decoded.frames, decoded.delaysMs);
                  if (icon != null) {
                     LteLog.LOGGER.info("[lte] rope icon loaded: {} frames={} {}x{}", new Object[]{key, decoded.frames.length, decoded.frames[0].getWidth(), decoded.frames[0].getHeight()});
                  }

                  return icon;
               } else {
                  return null;
               }
            } else {
               return null;
            }
         }
      } catch (Throwable var5) {
         LteLog.LOGGER.warn("[lte] rope icons: could not load {}", key, var5);
         return null;
      }
   }

   private static RopeIconCache.Icon registerIcon(String key, BufferedImage[] frames, int[] delaysMs) {
      if (frames != null && frames.length != 0 && frames[0] != null) {
         Minecraft client = Minecraft.getInstance();
         if (client == null) {
            return null;
         } else {
            TextureManager textures = client.getTextureManager();
            ResourceLocation id = new ResourceLocation("mtrlte", "rope_icon/" + Integer.toHexString(key.hashCode()));
            NativeImage first = toNativeImage(frames[0]);

            DynamicTexture texture;
            try {
               texture = new DynamicTexture(first);
               textures.register(id, texture);
            } catch (Throwable var15) {
               try {
                  first.close();
               } catch (Throwable var14) {
               }

               LteLog.LOGGER.warn("[lte] rope icons: could not register texture for {}", key, var15);
               return null;
            }

            long totalMs = 0L;

            for(int d : delaysMs) {
               totalMs += (long)d;
            }

            ASPECTS.put(key, (double)frames[0].getWidth() / (double)frames[0].getHeight());
            return new RopeIconCache.Icon(id, texture, frames, delaysMs, totalMs);
         }
      } else {
         return null;
      }
   }

   private static RopeIconCache.Decoded decodeBytes(byte[] bytes) throws IOException {
      if (bytes != null && bytes.length != 0) {
         if (isGif(bytes)) {
            RopeIconCache.Decoded decoded = decodeGif(bytes);
            if (decoded != null && decoded.frames != null && decoded.frames.length != 0) {
               int[] delaysMs = new int[decoded.frames.length];
               if (decoded.delaysMs != null) {
                  System.arraycopy(decoded.delaysMs, 0, delaysMs, 0, Math.min(delaysMs.length, decoded.delaysMs.length));
               }

               return new RopeIconCache.Decoded(decoded.frames, delaysMs);
            } else {
               return null;
            }
         } else {
            InputStream in = new ByteArrayInputStream(bytes);

            RopeIconCache.Decoded var8;
            label46: {
               try {
                  BufferedImage raw = ImageIO.read(in);
                  if (raw == null) {
                     var8 = null;
                     break label46;
                  }

                  var8 = new RopeIconCache.Decoded(new BufferedImage[]{toArgb(raw)}, new int[]{0});
               } catch (Throwable var5) {
                  try {
                     in.close();
                  } catch (Throwable var4) {
                     var5.addSuppressed(var4);
                  }

                  throw var5;
               }

               in.close();
               return var8;
            }

            in.close();
            return var8;
         }
      } else {
         return null;
      }
   }

   private static RopeIconCache.Decoded decodeWebBytes(byte[] bytes) throws IOException {
      if (bytes != null && bytes.length != 0) {
         ImageInputStream iis = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes));

         try {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
               throw new IOException("\u4e0d\u652f\u6301\u7684\u56fe\u7247\u683c\u5f0f");
            }

            ImageReader reader = (ImageReader)readers.next();

            try {
               reader.setInput(iis, false);
               if ("gif".equalsIgnoreCase(reader.getFormatName())) {
                  int[] canvas = canvasSizeOf(reader);

                  int count;
                  try {
                     count = reader.getNumImages(true);
                  } catch (IOException var17) {
                     count = 1;
                  }

                  if (count <= 0) {
                     count = 1;
                  }

                  checkWebSize(canvas[0], canvas[1], Math.min(count, 400));
               } else {
                  checkWebSize(reader.getWidth(0), reader.getHeight(0), 1);
               }
            } finally {
               try {
                  reader.dispose();
               } catch (Throwable var16) {
               }

            }
         } catch (Throwable var19) {
            try {
               iis.close();
            } catch (Throwable var15) {
               var19.addSuppressed(var15);
            }

            throw var19;
         }

         iis.close();
         RopeIconCache.Decoded decoded = decodeBytes(bytes);
         if (decoded != null && decoded.frames != null && decoded.frames.length != 0) {
            BufferedImage first = decoded.frames[0];
            checkWebSize(first.getWidth(), first.getHeight(), decoded.frames.length);
            return decoded;
         } else {
            throw new IOException("\u65e0\u6cd5\u89e3\u7801\u56fe\u7247");
         }
      } else {
         throw new IOException("\u56fe\u5e8a\u8fd4\u56de\u7a7a\u5185\u5bb9");
      }
   }

   private static void checkWebSize(int width, int height, int frames) throws IOException {
      if (width <= 0 || height <= 0 || width > 4096 || height > 4096 || (long)width * (long)height * (long)Math.max(1, frames) > 4194304L) {
         throw new IOException("\u56fe\u7247\u5206\u8fa8\u7387\u8fc7\u5927");
      }
   }

   private static RopeIconCache.Decoded decodeGif(byte[] data) throws IOException {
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
            } catch (IOException var37) {
               count = 1;
            }

            if (count <= 0) {
               count = 1;
            }

            int var40 = Math.min(count, 400);
            int[] canvas = canvasSizeOf(reader);
            int screenW = Math.max(1, canvas[0]);
            int screenH = Math.max(1, canvas[1]);
            int[] delaysMs = new int[var40];
            List<BufferedImage> images = new ArrayList(var40);
            BufferedImage canvasImg = new BufferedImage(screenW, screenH, 2);
            BufferedImage savedBefore = null;
            RopeIconCache.FrameMeta previous = null;

            for(int i = 0; i < var40; ++i) {
               RopeIconCache.FrameMeta meta;
               try {
                  meta = metaOf(reader.getImageMetadata(i), screenW, screenH);
               } catch (Throwable var36) {
                  meta = RopeIconCache.FrameMeta.fallback(screenW, screenH);
               }

               if (previous != null) {
                  if (previous.disposal == 1) {
                     Graphics2D g = canvasImg.createGraphics();

                     try {
                        g.setComposite(AlphaComposite.Clear);
                        g.fillRect(previous.x, previous.y, Math.max(1, previous.w), Math.max(1, previous.h));
                     } finally {
                        g.dispose();
                     }
                  } else if (previous.disposal == 2 && savedBefore != null) {
                     canvasImg = copyOf(savedBefore);
                  }
               }

               savedBefore = meta.disposal == 2 ? copyOf(canvasImg) : null;
               BufferedImage patch = reader.read(i);
               if (patch != null) {
                  Graphics2D g = canvasImg.createGraphics();

                  try {
                     g.drawImage(patch, meta.x, meta.y, (ImageObserver)null);
                  } finally {
                     g.dispose();
                  }
               }

               images.add(copyOf(canvasImg));
               delaysMs[i] = Math.max(1, meta.delayCs) * 10;
               previous = meta;
            }

            if (images.isEmpty()) {
               return null;
            }

            return new RopeIconCache.Decoded((BufferedImage[])images.toArray(new BufferedImage[0]), delaysMs);
         }

         return null;
      } finally {
         closeQuietly(iis, reader);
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
         return new int[]{Math.max(1, reader.getWidth(0)), Math.max(1, reader.getHeight(0))};
      } catch (Throwable var6) {
         return new int[]{1, 1};
      }
   }

   private static RopeIconCache.FrameMeta metaOf(IIOMetadata metadata, int screenW, int screenH) {
      if (metadata == null) {
         return RopeIconCache.FrameMeta.fallback(screenW, screenH);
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
                        disposal = RopeIconCache.FrameMeta.disposalOf(disposalNode.getNodeValue());
                     }
                  }
               }
            }
         } catch (Throwable var14) {
         }

         return new RopeIconCache.FrameMeta(x, y, w, h, delayCs <= 0 ? 10 : delayCs, disposal);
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

   private static BufferedImage toArgb(BufferedImage source) {
      int w = Math.max(1, source.getWidth());
      int h = Math.max(1, source.getHeight());
      BufferedImage out = new BufferedImage(w, h, 2);
      Graphics2D g = out.createGraphics();

      try {
         g.setComposite(AlphaComposite.Src);
         g.drawImage(source, 0, 0, (ImageObserver)null);
      } finally {
         g.dispose();
      }

      return out;
   }

   private static BufferedImage copyOf(BufferedImage source) {
      return toArgb(source);
   }

   private static NativeImage toNativeImage(BufferedImage source) {
      int w = Math.max(1, source.getWidth());
      int h = Math.max(1, source.getHeight());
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

   private static void closeQuietly(ImageInputStream iis, ImageReader reader) {
      if (iis != null) {
         try {
            iis.close();
         } catch (IOException var4) {
         }
      }

      if (reader != null) {
         try {
            reader.dispose();
         } catch (Throwable var3) {
         }
      }

   }

   private static record Decoded(BufferedImage[] frames, int[] delaysMs) {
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

      static RopeIconCache.FrameMeta fallback(int screenW, int screenH) {
         return new RopeIconCache.FrameMeta(0, 0, screenW, screenH, 10, 0);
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

   private static final class Icon {
      final ResourceLocation textureId;
      final DynamicTexture texture;
      final BufferedImage[] frames;
      final int[] delaysMs;
      final long totalMs;
      private int shown = -1;

      Icon(ResourceLocation textureId, DynamicTexture texture, BufferedImage[] frames, int[] delaysMs, long totalMs) {
         this.textureId = textureId;
         this.texture = texture;
         this.frames = frames;
         this.delaysMs = delaysMs;
         this.totalMs = totalMs;
      }

      ResourceLocation frameAt(long elapsedMs) {
         if (this.textureId != null && this.frames != null && this.frames.length != 0) {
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

               return this.textureId;
            } else {
               return this.textureId;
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
         }

      }
   }

   private static final class UrlEntry {
      static final int PENDING = 0;
      static final int READY = 1;
      static final int FAILED = 2;
      volatile int state = 0;
      volatile String error = "";
      volatile BufferedImage[] frames;
      volatile int[] delaysMs;
   }
}
