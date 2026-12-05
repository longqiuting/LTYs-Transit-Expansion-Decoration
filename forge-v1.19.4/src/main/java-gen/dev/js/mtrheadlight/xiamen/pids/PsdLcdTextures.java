package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.NativeImage.Format;
import dev.js.mtrheadlight.LteLog;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

public final class PsdLcdTextures {
   private static final long TTL_MS = 30000L;
   private static final Map<String, PsdLcdTextures.Entry> ENTRIES = new HashMap();
   private static boolean warned;

   private PsdLcdTextures() {
   }

   static PsdLcdTextures.Entry acquire(String key, int width, int height) {
      long now = System.currentTimeMillis();
      PsdLcdTextures.Entry existing = (PsdLcdTextures.Entry)ENTRIES.get(key);
      if (existing != null && existing.width == width && existing.height == height && stillRegistered(existing)) {
         existing.lastUse = now;
         return existing;
      } else {
         if (existing != null) {
            release(key);
         }

         try {
            NativeImage image = new NativeImage(Format.RGBA, width, height, true);
            DynamicTexture texture = new DynamicTexture(image);
            ResourceLocation id = Minecraft.getInstance().getTextureManager().register("psd_lcd_" + key.replaceAll("[^A-Za-z0-9_]", "_"), texture);
            PsdLcdTextures.Entry entry = new PsdLcdTextures.Entry();
            entry.id = id;
            entry.texture = texture;
            entry.width = width;
            entry.height = height;
            entry.lastUse = now;
            ENTRIES.put(key, entry);
            return entry;
         } catch (Throwable var10) {
            if (!warned) {
               warned = true;
               LteLog.LOGGER.warn("[lte] psd lcd: cannot create dynamic texture", var10);
            }

            return null;
         }
      }
   }

   /**
    * 每个键上一次重绘的时间（毫秒）—— 与 Entry 解耦，贴图被重建也不会丢。
    */
   private static final Map<String, Long> PAINT_AT = new HashMap();

   /** 这个键是否到了可以重绘的时间（护栏：内容再抖也不会每帧重画整屏）。 */
   static boolean mayPaint(String key, long intervalMs) {
      long now = System.currentTimeMillis();
      Long last = (Long)PAINT_AT.get(key);
      if (last != null && now - last < intervalMs) {
         return false;
      } else {
         if (PAINT_AT.size() > 256) {
            PAINT_AT.clear();
         }

         PAINT_AT.put(key, now);
         return true;
      }
   }

   static void upload(PsdLcdTextures.Entry entry, BufferedImage image) {
      if (entry != null && image != null && entry.texture != null) {
         NativeImage target = entry.texture.getPixels();
         if (target != null && target.getWidth() == image.getWidth() && target.getHeight() == image.getHeight()) {
            int w = image.getWidth();
            int h = image.getHeight();
            int[] pixels = image.getRGB(0, 0, w, h, (int[])null, 0, w);
            int[] old = entry.lastPixels;
            // 脏矩形：只把变化的像素写进贴图。以前是全图两次 getRGB + 最多 29 万次 setPixelRGBA，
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
               for(int y = 0; y < h; ++y) {
                  int row = y * w;

                  for(int x = 0; x < w; ++x) {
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
               for(int y = minY; y <= maxY; ++y) {
                  int row = y * w;

                  for(int x = minX; x <= maxX; ++x) {
                     int argb = pixels[row + x];
                     target.setPixelRGBA(x, y, argb & -16711936 | (argb & 255) << 16 | argb >> 16 & 255);
                  }
               }

               entry.texture.upload();
            }

            entry.lastPixels = pixels;
            entry.last = image;
         }
      }
   }

   private static boolean stillRegistered(PsdLcdTextures.Entry entry) {
      try {
         Minecraft client = Minecraft.getInstance();
         return client != null && client.getTextureManager().getTexture(entry.id) == entry.texture;
      } catch (Throwable var2) {
         return false;
      }
   }

   static void invalidateTicker(String key) {
      PsdLcdTextures.Entry entry = (PsdLcdTextures.Entry)ENTRIES.get(key + "|ticker");
      if (entry != null) {
         entry.lastPhasePx = Integer.MIN_VALUE;
      }

   }

   public static void sweep() {
      if (!ENTRIES.isEmpty()) {
         long now = System.currentTimeMillis();
         Iterator<java.util.Map.Entry<String, PsdLcdTextures.Entry>> it = ENTRIES.entrySet().iterator();

         while(it.hasNext()) {
            PsdLcdTextures.Entry entry = (PsdLcdTextures.Entry)((java.util.Map.Entry)it.next()).getValue();
            if (now - entry.lastUse > 30000L) {
               it.remove();
               destroy(entry);
            }
         }

      }
   }

   private static void release(String key) {
      PsdLcdTextures.Entry entry = (PsdLcdTextures.Entry)ENTRIES.remove(key);
      if (entry != null) {
         destroy(entry);
      }

   }

   private static void destroy(PsdLcdTextures.Entry entry) {
      try {
         if (entry.id != null && Minecraft.getInstance() != null) {
            Minecraft.getInstance().getTextureManager().release(entry.id);
         }
      } catch (Throwable var2) {
      }

   }

   public static void clear() {
      for(PsdLcdTextures.Entry entry : ENTRIES.values()) {
         destroy(entry);
      }

      ENTRIES.clear();
   }

   static final class Entry {
      ResourceLocation id;
      DynamicTexture texture;
      int width;
      int height;
      String hash = "";
      BufferedImage last;
      /** 上一帧的 ARGB 像素（脏矩形比较用；不再对 BufferedImage 反复 getRGB）。 */
      int[] lastPixels;
      int lastPhasePx = Integer.MIN_VALUE;
      long lastUse;
   }
}
