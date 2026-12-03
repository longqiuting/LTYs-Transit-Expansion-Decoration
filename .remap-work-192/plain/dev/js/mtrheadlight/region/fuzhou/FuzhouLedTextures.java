package dev.js.mtrheadlight.region.fuzhou;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.NativeImage.Format;
import dev.js.mtrheadlight.LteLog;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

public final class FuzhouLedTextures {
   private static final int DOT = 3;
   private static final int DOT_FILL = 2;
   private static final int LED_COLOR = 3121996;
   private static final int FONT_SIZE = 12;
   private static final int MAX_TEXT = 64;
   private static final long TTL_MS = 10000L;
   private static final long SWEEP_INTERVAL_MS = 5000L;
   private static final Map<String, FuzhouLedTextures.Entry> ENTRIES = new HashMap();
   private static long lastSweep;

   private FuzhouLedTextures() {
   }

   public static FuzhouLedTextures.Entry get(String rawText) {
      String text = truncate(rawText);
      FuzhouLedTextures.Entry cached = (FuzhouLedTextures.Entry)ENTRIES.get(text);
      if (cached != null) {
         cached.lastUse = System.currentTimeMillis();
         return cached;
      } else {
         try {
            FuzhouLedTextures.Entry entry = build(text);
            ENTRIES.put(text, entry);
            sweep();
            return entry;
         } catch (Throwable var4) {
            LteLog.LOGGER.warn("[lte] led texture unavailable", var4);
            return null;
         }
      }
   }

   public static void sweep() {
      long now = System.currentTimeMillis();
      if (now - lastSweep >= 5000L) {
         lastSweep = now;
         Iterator<java.util.Map.Entry<String, FuzhouLedTextures.Entry>> it = ENTRIES.entrySet().iterator();

         while(it.hasNext()) {
            FuzhouLedTextures.Entry entry = (FuzhouLedTextures.Entry)((java.util.Map.Entry)it.next()).getValue();
            if (now - entry.lastUse > 10000L) {
               it.remove();
               destroy(entry);
            }
         }

      }
   }

   public static void clear() {
      for(FuzhouLedTextures.Entry entry : ENTRIES.values()) {
         destroy(entry);
      }

      ENTRIES.clear();
      lastSweep = 0L;
   }

   private static void destroy(FuzhouLedTextures.Entry entry) {
      try {
         Minecraft.getInstance().getTextureManager().release(entry.id);
      } catch (Throwable var2) {
         LteLog.LOGGER.debug("[lte] led texture could not be released", var2);
      }

   }

   private static String truncate(String rawText) {
      if (rawText != null && !rawText.isEmpty()) {
         return rawText.length() > 64 ? rawText.substring(0, 64) : rawText;
      } else {
         return "\u6b63\u5e38\u670d\u52a1";
      }
   }

   private static ResourceLocation idOf(String text) {
      StringBuilder slug = new StringBuilder();

      for(int i = 0; i < text.length() && slug.length() < 16; ++i) {
         char c = text.charAt(i);
         slug.append(c < 128 && Character.isLetterOrDigit(c) ? Character.toLowerCase(c) : '_');
      }

      return new ResourceLocation("mtrlte", "led/" + String.valueOf(slug) + "_" + Integer.toHexString(text.hashCode()));
   }

   private static FuzhouLedTextures.Entry build(String text) {
      Font font = new Font("SansSerif", 1, 12);
      BufferedImage probe = new BufferedImage(1, 1, 2);
      Graphics2D pg = probe.createGraphics();
      pg.setFont(font);
      int textWidth = Math.max(1, pg.getFontMetrics().stringWidth(text));
      int textHeight = Math.max(1, pg.getFontMetrics().getHeight());
      pg.dispose();
      BufferedImage mask = new BufferedImage(textWidth, textHeight, 2);
      Graphics2D g = mask.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
      g.scale(0.72D, 1.0D);
      g.setFont(font);
      g.setColor(Color.WHITE);
      g.drawString(text, 0, pg.getFontMetrics(font).getAscent());
      g.dispose();
      int outW = textWidth * 3;
      int outH = textHeight * 3;
      NativeImage image = new NativeImage(Format.RGBA, outW, outH, true);

      try {
         int r = 47;
         int gg = 163;
         int b = 76;

         for(int y = 0; y < textHeight; ++y) {
            for(int x = 0; x < textWidth; ++x) {
               if (mask.getRGB(x, y) >>> 24 > 96) {
                  for(int dy = 0; dy < 2; ++dy) {
                     for(int dx = 0; dx < 2; ++dx) {
                        image.setPixelRGBA(x * 3 + dx, y * 3 + dy, -11754705);
                     }
                  }
               }
            }
         }

         ResourceLocation id = idOf(text);
         DynamicTexture texture = new DynamicTexture(image);
         Minecraft.getInstance().getTextureManager().register(id, texture);
         return new FuzhouLedTextures.Entry(id, (float)outW / (float)outH, texture);
      } catch (Throwable var18) {
         image.close();
         throw var18;
      }
   }

   public static final class Entry {
      public final ResourceLocation id;
      public final float aspect;
      private final DynamicTexture texture;
      private volatile long lastUse;

      Entry(ResourceLocation id, float aspect, DynamicTexture texture) {
         this.id = id;
         this.aspect = aspect;
         this.texture = texture;
         this.lastUse = System.currentTimeMillis();
      }
   }
}
