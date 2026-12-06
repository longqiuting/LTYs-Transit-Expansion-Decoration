package dev.js.mtrheadlight.xiamen.sz;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.NativeImage.Format;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.ShenzhenDirectionArrow;
import dev.js.mtrheadlight.xiamen.ShenzhenDirectionPanel;
import dev.js.mtrheadlight.xiamen.ShenzhenRouteMap;
import dev.js.mtrheadlight.xiamen.XiamenDirectionArrow;
import mtr.data.Station;
import mtr.client.ClientData;
import dev.js.mtrheadlight.xiamen.XiamenStripPainter;
import dev.js.mtrheadlight.xiamen.XiamenDirectionPanel;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import dev.js.mtrheadlight.forge.platform.Resources;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import dev.js.mtrheadlight.forge.platform.Net;

public final class ShenzhenRouteCache {
   private static final String NAMESPACE = "mtrlte";
   private static final String BRAND_SHENZHEN = "sz";
   private static final String BRAND_XIAMEN = "xm";
   private static final char KIND_TOP = 't';
   private static final char KIND_GLASS = 'g';
   private static final char KIND_DIRECTION = 'd';
   /** 部件：站名板（不依赖线路数据，只读本站站名）。 */
   private static final char KIND_NAME = 'n';
   private static final Map<String, ShenzhenRouteCache.Entry> ENTRIES = new ConcurrentHashMap();
   private static volatile boolean warned;
   private static boolean eventsRegistered;

   private ShenzhenRouteCache() {
   }

   public static ResourceLocation stationPanel(long platformId, int direction, float aspectRatio, boolean transparent) {
      return get(BRAND_SHENZHEN, 't', platformId, direction, aspectRatio, transparent, true, (data, dir, aspect, clear) -> ShenzhenDirectionPanel.paint(data.currentCjk, data.currentEn, data.prevCjk, data.prevEn, data.nextCjk, data.nextEn, data.lineRgb, dir, aspect, clear));
   }

   public static ResourceLocation routeMap(long platformId, int direction, float aspectRatio, boolean transparent) {
      return get(BRAND_SHENZHEN, 'g', platformId, direction, aspectRatio, transparent, true, (data, dir, aspect, clear) -> ShenzhenRouteMap.paint(data.names, data.namesEn, data.currentIndex, data.lineRgb, data.interchanges, dir, aspect, clear));
   }

   public static ResourceLocation directionArrow(long platformId, int direction, float aspectRatio, boolean transparent) {
      return get(BRAND_SHENZHEN, 'd', platformId, direction, aspectRatio, transparent, true, (data, dir, aspect, clear) -> ShenzhenDirectionArrow.paint(data.terminalCjk, data.terminalEn, data.lineRgb, data.lineNumber, dir, aspect, clear));
   }

   /** 厦门款「往 XX 方向」段：缓存键带品牌 xm，和深圳那张分开存（同站台同方向也不会互相顶）。 */
   public static ResourceLocation xiamenDirectionArrow(long platformId, int direction, float aspectRatio, boolean transparent) {
      return get(BRAND_XIAMEN, 'd', platformId, direction, aspectRatio, transparent, true, (data, dir, aspect, clear) -> XiamenDirectionArrow.paint(data.terminalCjk, data.terminalEn, data.nextCjk, data.nextEn, data.lineRgb, dir, aspect, clear));
   }

   /** 厦门款「本站站名」段：白底 + 中文大 + 英文小（XiamenDirectionPanel#paint），缓存键带品牌 xm。 */
   public static ResourceLocation xiamenStationPanel(long platformId, int direction, float aspectRatio, boolean transparent) {
      return get(BRAND_XIAMEN, 't', platformId, direction, aspectRatio, transparent, true, (data, dir, aspect, clear) -> XiamenDirectionPanel.paint(data.currentCjk, data.currentEn, aspect));
   }

   /** 厦门款站名板（不依赖线路数据）：只要站台能对应到车站就一定有图；玻璃正面 / 背面共用。 */
   public static ResourceLocation xiamenStationName(long platformId, float aspectRatio, boolean transparent) {
      return get(BRAND_XIAMEN, 'n', platformId, 0, aspectRatio, transparent, false, (data, dir, aspect, clear) -> {
         Station station = (Station)ClientData.DATA_CACHE.platformIdToStation.get(platformId);
         if (station == null || station.name == null || station.name.isEmpty()) {
            return null;
         } else {
            return XiamenDirectionPanel.paint(XiamenStripPainter.cjkPart(station.name), XiamenStripPainter.enPart(station.name), aspect);
         }
      });
   }

   private static ResourceLocation get(String brand, char kind, long platformId, int direction, float aspectRatio, boolean transparent, boolean needsRouteData, ShenzhenRouteCache.Painter painter) {
      if (platformId != 0L && aspectRatio > 0.05F) {
         Minecraft client = Minecraft.getInstance();
         if (client != null && client.isSameThread()) {
            int dir = direction & 3;
            int aspectBits = Float.floatToIntBits(aspectRatio);
            String key = brand + "|" + kind + "|" + (transparent ? "tr" : "op") + "|" + platformId + "|" + dir + "|" + Integer.toHexString(aspectBits);
            ShenzhenRouteCache.Entry existing = (ShenzhenRouteCache.Entry)ENTRIES.get(key);
            if (existing != null) {
               if (stillRegistered(client, existing)) {
                  return existing.id;
               }

               ENTRIES.remove(key);
               destroy(client, existing);
            }

            try {
               ShenzhenRouteData data;
               if (needsRouteData) {
                  data = ShenzhenRouteData.load(platformId);
                  if (data == null) {
                     return null;
                  }

                  if (kind != 't' && !data.hasRoute()) {
                     return null;
                  }
               } else {
                  data = null;
               }

               {
                  BufferedImage image = painter.paint(data, dir, aspectRatio, transparent);
                  if (image == null) {
                     return null;
                  } else {
                     ResourceLocation id = idOf(brand, kind, platformId, dir, aspectBits, transparent);
                     DynamicTexture texture = new DynamicTexture(toNativeImage(image));
                     client.getTextureManager().register(id, texture);
                     ENTRIES.put(key, new ShenzhenRouteCache.Entry(id, texture));
                     return id;
                  }
               }
            } catch (Throwable var16) {
               if (!warned) {
                  warned = true;
                  LteLog.LOGGER.warn("[lte] sz route cache: cannot build the panel texture", var16);
               }

               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   private static ResourceLocation idOf(String brand, char kind, long platformId, int direction, int aspectBits, boolean transparent) {
      String path = "dynamic/" + brand + "_" + kind + (transparent ? "t" : "w") + direction + "_" + Long.toString(platformId, 36) + "_" + Integer.toHexString(aspectBits);
      return new ResourceLocation("mtrlte", path);
   }

   private static boolean stillRegistered(Minecraft client, ShenzhenRouteCache.Entry entry) {
      try {
         return client.getTextureManager().getTexture(entry.id) == entry.texture;
      } catch (Throwable var3) {
         return false;
      }
   }

   public static void clear() {
      Minecraft client = Minecraft.getInstance();

      for(ShenzhenRouteCache.Entry entry : ENTRIES.values()) {
         destroy(client, entry);
      }

      ENTRIES.clear();
   }

   private static void destroy(Minecraft client, ShenzhenRouteCache.Entry entry) {
      try {
         if (client != null && entry.id != null) {
            client.getTextureManager().release(entry.id);
         }
      } catch (Throwable var3) {
      }

   }

   public static synchronized void registerClientEvents() {
      if (!eventsRegistered) {
         eventsRegistered = true;

         try {
            /* CLIENT_STOPPING：Forge 无等价事件（进程退出时回收） */
         } catch (Throwable var3) {
            LteLog.LOGGER.warn("[lte] sz route cache: could not hook client stopping", var3);
         }

         try {
            Net.onDisconnect(() -> clear());
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] sz route cache: could not hook disconnect", var2);
         }

         try {
            Resources.registerClient(new ShenzhenRouteCache.CacheReloadListener());
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] sz route cache: reload listener unavailable", var1);
         }

      }
   }

   private static NativeImage toNativeImage(BufferedImage image) {
      int w = image.getWidth();
      int h = image.getHeight();
      int[] argb = image.getRGB(0, 0, w, h, (int[])null, 0, w);
      NativeImage nativeImage = new NativeImage(Format.RGBA, w, h, false);

      for(int y = 0; y < h; ++y) {
         int row = y * w;

         for(int x = 0; x < w; ++x) {
            int color = argb[row + x];
            int a = color >>> 24 & 255;
            int quantized = a < 64 ? 0 : -16777216 | color & 16777215;
            nativeImage.setPixelRGBA(x, y, quantized & -16711936 | (quantized & 16711680) >>> 16 | (quantized & 255) << 16);
         }
      }

      return nativeImage;
   }

   private static final class CacheReloadListener implements Resources.ReloadListener {
      public ResourceLocation getFabricId() {
         return new ResourceLocation("mtrlte", "sz_route_cache");
      }

      public CompletableFuture<Void> load(ResourceManager manager, ProfilerFiller profiler, Executor executor) {
         return CompletableFuture.completedFuture((Void)null);
      }

      public CompletableFuture<Void> apply(Void data, ResourceManager manager, ProfilerFiller profiler, Executor executor) {
         try {
            ShenzhenRouteCache.clear();
         } catch (Throwable var6) {
            LteLog.LOGGER.warn("[lte] sz route cache: could not clear on reload", var6);
         }

         return CompletableFuture.completedFuture((Void)null);
      }
   }

   private static final class Entry {
      final ResourceLocation id;
      final DynamicTexture texture;

      Entry(ResourceLocation id, DynamicTexture texture) {
         this.id = id;
         this.texture = texture;
      }
   }

   @FunctionalInterface
   private interface Painter {
      BufferedImage paint(ShenzhenRouteData var1, int var2, float var3, boolean var4);
   }
}
