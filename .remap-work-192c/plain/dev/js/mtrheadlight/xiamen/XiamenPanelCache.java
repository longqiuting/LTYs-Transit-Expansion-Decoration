package dev.js.mtrheadlight.xiamen;

import com.mojang.blaze3d.platform.NativeImage;
import dev.js.mtrheadlight.LteLog;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import mtr.client.ClientData;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStopping;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public final class XiamenPanelCache {
   private static final String NAMESPACE = "mtrlte";
   private static final char KIND_TOP = 't';
   private static final char KIND_GLASS = 'g';
   private static final char KIND_DIRECTION = 'd';
   private static final Map<String, XiamenPanelCache.Entry> ENTRIES = new ConcurrentHashMap();
   private static volatile boolean warned;
   private static boolean eventsRegistered;

   private XiamenPanelCache() {
   }

   public static ResourceLocation topPanel(long platformId, int direction, float aspectRatio) {
      return get('t', platformId, direction, aspectRatio, true, () -> XiamenRouteStrip.paint(platformId, false, (direction & 3) == 2, aspectRatio, true));
   }

   public static ResourceLocation glassPanel(long platformId, int direction, float aspectRatio) {
      return get('g', platformId, direction, aspectRatio, false, () -> XiamenRouteStrip.paint(platformId, false, (direction & 3) == 2, aspectRatio, false));
   }

   public static ResourceLocation directionPanel(long platformId, int direction, float aspectRatio) {
      int dir = direction & 3;
      return get('d', platformId, dir, aspectRatio, false, () -> XiamenRouteStrip.directionArrow(platformId, (dir & 1) != 0, (dir & 2) != 0, true, aspectRatio));
   }

   public static ResourceLocation stationName(long platformId, float aspectRatio) {
      try {
         return ClientData.DATA_CACHE.getSingleRowStationName(platformId, aspectRatio).resourceLocation;
      } catch (Throwable var4) {
         return null;
      }
   }

   public static ResourceLocation mtrRouteMap(long platformId, boolean flip, float aspectRatio, boolean transparent) {
      try {
         return ClientData.DATA_CACHE.getRouteMap(platformId, flip, false, aspectRatio, transparent).resourceLocation;
      } catch (Throwable var6) {
         return null;
      }
   }

   private static ResourceLocation get(char kind, long platformId, int direction, float aspectRatio, boolean transparent, XiamenPanelCache.Painter painter) {
      if (platformId != 0L && aspectRatio > 0.05F) {
         Minecraft client = Minecraft.getInstance();
         if (client != null && client.isSameThread()) {
            int dir = direction & 3;
            int aspectBits = Float.floatToIntBits(aspectRatio);
            String key = kind + "|" + (transparent ? "tr" : "op") + "|" + platformId + "|" + dir + "|" + Integer.toHexString(aspectBits);
            XiamenPanelCache.Entry existing = (XiamenPanelCache.Entry)ENTRIES.get(key);
            if (existing != null) {
               if (stillRegistered(client, existing)) {
                  return existing.id;
               }

               ENTRIES.remove(key);
               destroy(client, existing);
            }

            try {
               NativeImage image;
               try {
                  image = painter.paint();
               } catch (Throwable var15) {
                  return null;
               }

               if (image == null) {
                  return null;
               } else {
                  ResourceLocation id = idOf(kind, platformId, dir, aspectBits, transparent);
                  DynamicTexture texture = new DynamicTexture(image);
                  client.getTextureManager().register(id, texture);
                  ENTRIES.put(key, new XiamenPanelCache.Entry(id, texture));
                  return id;
               }
            } catch (Throwable var16) {
               if (!warned) {
                  warned = true;
                  LteLog.LOGGER.warn("[lte] xiamen panel cache: cannot build the panel texture", var16);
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

   private static ResourceLocation idOf(char kind, long platformId, int direction, int aspectBits, boolean transparent) {
      String path = "dynamic/xm_" + kind + (transparent ? "t" : "w") + direction + "_" + Long.toString(platformId, 36) + "_" + Integer.toHexString(aspectBits);
      return new ResourceLocation("mtrlte", path);
   }

   private static boolean stillRegistered(Minecraft client, XiamenPanelCache.Entry entry) {
      try {
         return client.getTextureManager().getTexture(entry.id) == entry.texture;
      } catch (Throwable var3) {
         return false;
      }
   }

   public static void clear() {
      Minecraft client = Minecraft.getInstance();

      for(XiamenPanelCache.Entry entry : ENTRIES.values()) {
         destroy(client, entry);
      }

      ENTRIES.clear();
   }

   private static void destroy(Minecraft client, XiamenPanelCache.Entry entry) {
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
            ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)(client) -> clear());
         } catch (Throwable var3) {
            LteLog.LOGGER.warn("[lte] xiamen panel cache: could not hook client stopping", var3);
         }

         try {
            ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> clear());
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] xiamen panel cache: could not hook disconnect", var2);
         }

         try {
            ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new XiamenPanelCache.CacheReloadListener());
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] xiamen panel cache: reload listener unavailable", var1);
         }

      }
   }

   private static final class CacheReloadListener implements SimpleResourceReloadListener<Void> {
      public ResourceLocation getFabricId() {
         return new ResourceLocation("mtrlte", "xiamen_panel_cache");
      }

      public CompletableFuture<Void> load(ResourceManager manager, ProfilerFiller profiler, Executor executor) {
         return CompletableFuture.completedFuture((Object)null);
      }

      public CompletableFuture<Void> apply(Void data, ResourceManager manager, ProfilerFiller profiler, Executor executor) {
         try {
            XiamenPanelCache.clear();
         } catch (Throwable var6) {
            LteLog.LOGGER.warn("[lte] xiamen panel cache: could not clear on reload", var6);
         }

         return CompletableFuture.completedFuture((Object)null);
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
      NativeImage paint();
   }
}
