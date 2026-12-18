package dev.js.mtrheadlight.region.fuzhou;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.platform.NativeImage.Format;
import dev.js.mtrheadlight.LteLog;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL30;

public final class FuzhouLedTextures {
   private static final int DOT = 3;
   private static final int DOT_FILL = 2;
   private static final int LED_COLOR = 3121996;
   private static final int EN_FONT_SIZE = 14;
   private static final int CN_FONT_SIZE = 21;
   private static final double SQUEEZE = 0.72D;
   private static final int LINE_GAP = 2;
   private static final int MAX_TEXT = 64;
   private static final long TTL_MS = 10000L;
   private static final long SWEEP_INTERVAL_MS = 5000L;
   private static final Map<String, FuzhouLedTextures.Entry> ENTRIES = new HashMap();
   private static final Map<String, String> FIT_CACHE = new HashMap();
   private static long lastSweep;
   private static final Font EN_FONT = new Font("SansSerif", 1, 14);
   private static final Font CN_FONT = new Font("SansSerif", 1, 21);

   private FuzhouLedTextures() {
   }

   public static FuzhouLedTextures.Entry get(String rawText, int color) {
      String text = truncate(rawText);
      int rgb = color & 16777215;
      String key = rgb + "#" + text;
      FuzhouLedTextures.Entry cached = (FuzhouLedTextures.Entry)ENTRIES.get(key);
      if (cached != null) {
         cached.lastUse = System.currentTimeMillis();
         return cached;
      } else {
         try {
            FuzhouLedTextures.Entry entry = build(text, rgb);
            ENTRIES.put(key, entry);
            sweep();
            return entry;
         } catch (Throwable var7) {
            LteLog.LOGGER.warn("[lte] led texture unavailable", var7);
            return null;
         }
      }
   }

   public static FuzhouLedTextures.Entry getFitted(String rawText, float maxAspect, int color) {
      String text = truncate(rawText);
      String key = text + "@" + Math.round(maxAspect * 1000.0F);
      String chosen = (String)FIT_CACHE.get(key);
      if (chosen == null) {
         chosen = fitSentence(text, maxAspect);
         FIT_CACHE.put(key, chosen);
      }

      return get(chosen, color);
   }

   public static void sweep() {
      long now = System.currentTimeMillis();
      if (now - lastSweep >= 5000L) {
         lastSweep = now;
         Iterator<java.util.Map.Entry<String, FuzhouLedTextures.Entry>> it = ENTRIES.entrySet().iterator();

         while(it.hasNext()) {
            java.util.Map.Entry<String, FuzhouLedTextures.Entry> entry = (java.util.Map.Entry)it.next();
            if (now - ((FuzhouLedTextures.Entry)entry.getValue()).lastUse > 10000L) {
               it.remove();
               destroy((FuzhouLedTextures.Entry)entry.getValue());
            }
         }

      }
   }

   public static void clear() {
      for(FuzhouLedTextures.Entry entry : ENTRIES.values()) {
         destroy(entry);
      }

      ENTRIES.clear();
      FIT_CACHE.clear();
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

   private static ResourceLocation idOf(String text, int color) {
      StringBuilder slug = new StringBuilder();

      for(int i = 0; i < text.length() && slug.length() < 16; ++i) {
         char c = text.charAt(i);
         slug.append(c < 128 && Character.isLetterOrDigit(c) ? Character.toLowerCase(c) : '_');
      }

      return new ResourceLocation("mtrlte", "led/" + String.valueOf(slug) + "_" + Integer.toHexString(text.hashCode() ^ color * 31));
   }

   private static FuzhouLedTextures.Lines split(String text) {
      int bar = text.indexOf(124);
      if (bar >= 0) {
         String cn = text.substring(0, bar);
         String en = text.substring(bar + 1);
         if (cn.isEmpty()) {
            cn = en;
            en = "";
         }

         return new FuzhouLedTextures.Lines(cn, en, !cn.isEmpty() && !en.isEmpty());
      } else {
         return containsCjk(text) ? new FuzhouLedTextures.Lines(text, "", false) : new FuzhouLedTextures.Lines("", text, false);
      }
   }

   private static boolean containsCjk(String text) {
      for(int i = 0; i < text.length(); ++i) {
         char c = text.charAt(i);
         if (c >= 11904 && c <= '\u9fff' || c >= '\uf900' && c <= '\ufaff') {
            return true;
         }
      }

      return false;
   }

   private static Font fontOf(String text, boolean cnLine) {
      return text != null && containsCjk(text) ? CN_FONT : EN_FONT;
   }

   private static FuzhouLedTextures.Metrics measure(String text, Font font) {
      BufferedImage probe = new BufferedImage(1, 1, 2);
      Graphics2D g = probe.createGraphics();
      g.setFont(font);
      FontMetrics fm = g.getFontMetrics();
      g.dispose();
      FuzhouLedTextures.Metrics m = new FuzhouLedTextures.Metrics();
      m.font = font;
      m.fm = fm;
      m.ascent = fm.getAscent();
      m.height = fm.getHeight();
      m.width = Math.max(1, (int)Math.round((double)fm.stringWidth(text) * 0.72D));
      return m;
   }

   private static String fitLine(String text, Font font, int maxW) {
      if (text != null && !text.isEmpty()) {
         FuzhouLedTextures.Metrics full = measure(text, font);
         if (full.width <= maxW) {
            return text;
         } else {
            String ellipsis = "\u2026\u2026";
            int ellW = measure("\u2026\u2026", font).width;
            int budget = maxW - ellW;
            if (budget <= 0) {
               return "\u2026\u2026";
            } else {
               StringBuilder sb = new StringBuilder();

               int cp;
               for(int i = 0; i < text.length(); i += Character.charCount(cp)) {
                  cp = text.codePointAt(i);
                  String next = (new StringBuilder(sb)).appendCodePoint(cp).toString();
                  if (measure(next, font).width > budget) {
                     break;
                  }

                  sb.appendCodePoint(cp);
               }

               return String.valueOf(sb) + "\u2026\u2026";
            }
         }
      } else {
         return "";
      }
   }

   private static String fitSentence(String text, float maxAspect) {
      FuzhouLedTextures.Lines lines = split(text);
      FuzhouLedTextures.Metrics mCn = lines.cn.isEmpty() ? null : measure(lines.cn, fontOf(lines.cn, true));
      FuzhouLedTextures.Metrics mEn = lines.en.isEmpty() ? null : measure(lines.en, fontOf(lines.en, false));
      int height = 0;
      if (mCn != null) {
         height += mCn.height;
      }

      if (mEn != null) {
         if (height > 0) {
            height += 2;
         }

         height += mEn.height;
      }

      if (height <= 0) {
         return text;
      } else {
         int maxW = Math.max(1, (int)Math.floor((double)(maxAspect * (float)height)));
         String cn = mCn == null ? "" : fitLine(lines.cn, mCn.font, maxW);
         String en = mEn == null ? "" : fitLine(lines.en, mEn.font, maxW);
         if (lines.two) {
            return cn + "|" + en;
         } else {
            return cn.isEmpty() ? en : cn;
         }
      }
   }

   private static FuzhouLedTextures.Entry build(String text, int color) {
      FuzhouLedTextures.Lines lines = split(text);
      List<FuzhouLedTextures.Metrics> metrics = new ArrayList();
      List<String> texts = new ArrayList();
      if (!lines.cn.isEmpty()) {
         texts.add(lines.cn);
         metrics.add(measure(lines.cn, fontOf(lines.cn, true)));
      }

      if (!lines.en.isEmpty()) {
         texts.add(lines.en);
         metrics.add(measure(lines.en, fontOf(lines.en, false)));
      }

      if (texts.isEmpty()) {
         texts.add(text);
         metrics.add(measure(text, EN_FONT));
      }

      int textWidth = 1;
      int textHeight = 0;

      for(FuzhouLedTextures.Metrics m : metrics) {
         textWidth = Math.max(textWidth, m.width);
         if (textHeight > 0) {
            textHeight += 2;
         }

         textHeight += m.height;
      }

      BufferedImage mask = new BufferedImage(textWidth, textHeight, 2);
      Graphics2D g = mask.createGraphics();
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
      g.setColor(Color.WHITE);
      int y = 0;

      for(int i = 0; i < texts.size(); ++i) {
         FuzhouLedTextures.Metrics m = (FuzhouLedTextures.Metrics)metrics.get(i);
         g.setFont(m.font);
         int lineW = m.width;
         int x = Math.max(0, (textWidth - lineW) / 2);
         AffineTransform old = g.getTransform();
         int lineTop = y;
         y += m.height + (i + 1 < texts.size() ? 2 : 0);
         g.translate(x, lineTop + m.ascent);
         g.scale(0.72D, 1.0D);
         g.drawString((String)texts.get(i), 0, 0);
         g.setTransform(old);
      }

      g.dispose();
      int outW = Math.max(1, textWidth * 3);
      int outH = Math.max(1, textHeight * 3);
      NativeImage image = new NativeImage(Format.RGBA, outW, outH, true);

      try {
         int r = color >> 16 & 255;
         int gg = color >> 8 & 255;
         int b = color & 255;
         int invisible = b << 16 | gg << 8 | r;

         for(int py = 0; py < outH; ++py) {
            for(int px = 0; px < outW; ++px) {
               image.setPixelRGBA(px, py, invisible);
            }
         }

         for(int py = 0; py < textHeight; ++py) {
            for(int px = 0; px < textWidth; ++px) {
               if (mask.getRGB(px, py) >>> 24 > 96) {
                  for(int dy = 0; dy < 2; ++dy) {
                     for(int dx = 0; dx < 2; ++dx) {
                        image.setPixelRGBA(px * 3 + dx, py * 3 + dy, -16777216 | b << 16 | gg << 8 | r);
                     }
                  }
               }
            }
         }

         ResourceLocation id = idOf(text, color);
         DynamicTexture texture = new FuzhouLedTextures.LedTexture(image);
         Minecraft.getInstance().getTextureManager().register(id, texture);
         return new FuzhouLedTextures.Entry(id, (float)outW / (float)outH, texture);
      } catch (Throwable var21) {
         image.close();
         throw var21;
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

   private static final class LedTexture extends DynamicTexture {
      LedTexture(NativeImage image) {
         super(image);

         try {
            int w = image.getWidth();
            int h = image.getHeight();
            int min = Math.min(w, h);
            int levels = min <= 1 ? 0 : 31 - Integer.numberOfLeadingZeros(min);
            if (levels <= 0) {
               this.setFilter(true, false);
               return;
            }

            TextureUtil.prepareImage(this.getId(), levels, w, h);
            this.upload();
            GlStateManager._bindTexture(this.getId());
            GL30.glGenerateMipmap(3553);
            this.setFilter(true, true);
         } catch (Throwable var7) {
            LteLog.LOGGER.warn("[lte] led texture mipmap unavailable", var7);

            try {
               this.setFilter(true, false);
            } catch (Throwable var6) {
            }
         }

      }
   }

   private static record Lines(String cn, String en, boolean two) {
   }

   private static final class Metrics {
      Font font;
      FontMetrics fm;
      int ascent;
      int height;
      int width;
   }
}
