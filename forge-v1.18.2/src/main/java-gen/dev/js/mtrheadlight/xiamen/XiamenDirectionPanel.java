package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

public final class XiamenDirectionPanel {
   public static final int IMG_HEIGHT = 256;
   public static final int MAX_WIDTH = 8192;
   public static final float PAD_RATIO = 0.055F;
   public static final float CJK_RATIO = 0.385F;
   public static final float EN_RATIO = 0.41F;
   public static final int TEXT_DARK = 1710618;
   public static volatile int lastWidth;
   public static volatile int lastHeight;
   public static volatile int lastCjkSize;
   public static volatile int lastEnSize;
   public static volatile boolean lastHasLeft;
   public static volatile boolean lastHasRight;

   private XiamenDirectionPanel() {
   }

   public static BufferedImage paint(String cjk, String en, float aspectRatio) {
      return paint(cjk, en, aspectRatio, false, false);
   }

   public static BufferedImage paint(String cjk, String en, float aspectRatio, boolean hasLeft, boolean hasRight) {
      return paint(cjk, en, aspectRatio, hasLeft, hasRight, false);
   }

   /**
    * <b>本站站名板</b>（门洞正上方那一格）：中文大字在上、英文小字在下，整块水平 / 垂直居中。
    *
    * <p>版式与 {@link #paint(String, String, float, boolean, boolean)} 完全一致，只多一个底色开关：</p>
    * <ul>
    *   <li>{@code transparent = true} —— <b>透明底 + 黑字</b>：吊板（全高 PSD top）用，
    *       白板来自方块模型本身，贴图只叠文字，与 MTR 3.6 的
    *       {@code RouteMapGenerator#generateStationName}（背景填 0、渲染时 tint 黑）同观感；</li>
    *   <li>{@code transparent = false} —— 白底 + 黑字：半高玻璃（APG glass）用。</li>
    * </ul>
    *
    * <p>MTR 3.2.2（旧版）只有 {@code generateSingleRowStationName}：白底 + 单行、字偏在一边，
    * 直接贴到吊板上就是一块大白板 —— 所以站名段改由这里自绘。</p>
    */
   public static BufferedImage stationPlate(String cjk, String en, float aspectRatio, boolean transparent) {
      return paint(cjk, en, aspectRatio, false, false, transparent);
   }

   /**
    * 统一实现：{@code transparent = true} 不铺底色（吊板站名板），{@code false} 铺不透明纯白（旧行为 / 玻璃）。
    */
   private static BufferedImage paint(String cjk, String en, float aspectRatio, boolean hasLeft, boolean hasRight, boolean transparent) {
      if (!(aspectRatio > 0.05F)) {
         return null;
      } else {
         int height = 256;
         int width = Math.max(height, Math.round((float)height * aspectRatio));
         if (width > 8192) {
            height = Math.max(48, Math.round((float)height * 8192.0F / (float)width));
            width = 8192;
         }

         if (width >= 16 && height >= 16) {
            BufferedImage image = new BufferedImage(width, height, 2);
            Graphics2D g = image.createGraphics();

            BufferedImage left;
            try {
               g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
               g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
               g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
               // 底色：玻璃 = 不透明纯白；吊板 = 透明（白板由方块模型出，贴图只叠文字）。
               if (!transparent) {
                  g.setColor(Color.WHITE);
                  g.fillRect(0, 0, width, height);
               }
               int pad = Math.max(2, Math.round((float)height * 0.055F));
               String line = cjk == null ? "" : cjk.trim();
               String enText = en == null ? "" : en.trim();
               if (!line.isEmpty() || !enText.isEmpty()) {
                  int avail = Math.max(8, width - pad * 2);
                  Font ref = XiamenStripPainter.font().deriveFont(1, 100.0F);
                  int cjkW100 = line.isEmpty() ? 0 : g.getFontMetrics(ref).stringWidth(line);
                  int enW100 = enText.isEmpty() ? 0 : g.getFontMetrics(ref).stringWidth(enText);
                  float cjkSize = Math.max(7.0F, (float)height * 0.385F);
                  if (cjkW100 > 0) {
                     cjkSize = Math.min(cjkSize, 100.0F * (float)avail / (float)cjkW100);
                  }

                  float enSize = cjkSize * 0.41F;
                  if (enW100 > 0) {
                     enSize = Math.min(enSize, 100.0F * (float)avail / (float)enW100);
                  }

                  if (line.isEmpty()) {
                     cjkSize = Math.max(7.0F, enSize / 0.41F);
                  }

                  cjkSize = Math.max(7.0F, cjkSize);
                  enSize = Math.max(5.0F, enSize);
                  Font cjkFont = ref.deriveFont(cjkSize);
                  Font enFont = ref.deriveFont(0, enSize);
                  FontMetrics cjkFm = g.getFontMetrics(cjkFont);
                  FontMetrics enFm = g.getFontMetrics(enFont);
                  int totalH = (line.isEmpty() ? 0 : cjkFm.getHeight()) + (enText.isEmpty() ? 0 : enFm.getHeight());
                  int availH = Math.max(8, height - pad * 2);
                  if (totalH > availH) {
                     float k = (float)availH / (float)totalH;
                     cjkSize = Math.max(6.0F, cjkSize * k);
                     enSize = Math.max(5.0F, enSize * k);
                     cjkFont = ref.deriveFont(cjkSize);
                     enFont = ref.deriveFont(0, enSize);
                     cjkFm = g.getFontMetrics(cjkFont);
                     enFm = g.getFontMetrics(enFont);
                     totalH = (line.isEmpty() ? 0 : cjkFm.getHeight()) + (enText.isEmpty() ? 0 : enFm.getHeight());
                  }

                  int cjkW = line.isEmpty() ? 0 : cjkFm.stringWidth(line);
                  int enW = enText.isEmpty() ? 0 : enFm.stringWidth(enText);
                  int blockTop = (height - totalH) / 2;
                  g.setColor(new Color(1710618));
                  int y = blockTop;
                  if (!line.isEmpty()) {
                     g.setFont(cjkFont);
                     g.drawString(line, (float)pad + (float)(avail - cjkW) / 2.0F, (float)(blockTop + cjkFm.getAscent()));
                     y = blockTop + cjkFm.getHeight();
                  }

                  if (!enText.isEmpty()) {
                     g.setFont(enFont);
                     g.drawString(enText, (float)pad + (float)(avail - enW) / 2.0F, (float)(y + enFm.getAscent()));
                  }

                  lastWidth = width;
                  lastHeight = height;
                  lastCjkSize = Math.round(cjkSize);
                  lastEnSize = Math.round(enSize);
                  lastHasLeft = hasLeft;
                  lastHasRight = hasRight;
                  return image;
               }

               lastHasLeft = hasLeft;
               lastHasRight = hasRight;
               left = image;
            } finally {
               g.dispose();
            }

            return left;
         } else {
            return null;
         }
      }
   }

   public static BufferedImage paintShenzhen(String curCjk, String curEn, String prevCjk, String prevEn, String nextCjk, String nextEn, int lineRgb, float aspectRatio) {
      if (!(aspectRatio > 0.05F)) {
         return null;
      } else {
         int height = 256;
         int width = Math.max(height, Math.round((float)height * aspectRatio));
         if (width > 8192) {
            height = Math.max(48, Math.round((float)height * 8192.0F / (float)width));
            width = 8192;
         }

         BufferedImage image = new BufferedImage(width, height, 2);
         Graphics2D g = image.createGraphics();

         try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            int pad = Math.max(2, Math.round((float)height * 0.055F));
            int lineY = Math.round((float)height * 0.72F);
            int stroke = Math.max(2, Math.round((float)height * 0.028F));
            int leftX = Math.round((float)width * 0.08F);
            int rightX = Math.round((float)width * 0.92F);
            int midX = width / 2;
            int radius = Math.max(3, Math.round((float)height * 0.038F));
            g.setStroke(new BasicStroke((float)stroke, 0, 0));
            g.setColor(new Color(176, 176, 176));
            g.drawLine(leftX, lineY, midX, lineY);
            Color lineColor = new Color(lineRgb >> 16 & 255, lineRgb >> 8 & 255, lineRgb & 255);
            g.setColor(lineColor);
            g.drawLine(midX, lineY, rightX - radius, lineY);
            int ah = Math.max(4, Math.round((float)height * 0.045F));
            int ax = rightX - radius - Math.round((float)height * 0.02F);
            g.setColor(lineColor);
            g.fillPolygon(new int[]{ax, ax - ah, ax - ah}, new int[]{lineY, lineY - ah / 2, lineY + ah / 2}, 3);
            g.setStroke(new BasicStroke((float)Math.max(2, stroke / 2)));
            g.setColor(new Color(176, 176, 176));
            g.drawOval(leftX - radius, lineY - radius, radius * 2, radius * 2);
            g.drawOval(rightX - radius, lineY - radius, radius * 2, radius * 2);
            g.setColor(new Color(224, 27, 27));
            g.fillOval(midX - radius, lineY - radius, radius * 2, radius * 2);
            Font base = XiamenStripPainter.font().deriveFont(1, 100.0F);
            drawFit(g, curCjk, base, Math.round((float)height * 0.26F), Math.round((float)width * 0.3F), Math.round((float)width * 0.4F), Math.round((float)height * 0.06F), Math.round((float)height * 0.3F), 1710618, true);
            drawFit(g, curEn, base.deriveFont(0, 100.0F), Math.round((float)height * 0.105F), Math.round((float)width * 0.34F), Math.round((float)width * 0.4F), Math.round((float)height * 0.34F), Math.round((float)height * 0.4F), 1710618, true);
            drawFit(g, prevCjk, base, Math.round((float)height * 0.135F), Math.round((float)width * 0.2F), Math.round((float)width * 0.02F), Math.round((float)height * 0.5F), Math.round((float)height * 0.58F), 9079434, false);
            drawFit(g, prevEn, base.deriveFont(0, 100.0F), Math.round((float)height * 0.075F), Math.round((float)width * 0.2F), Math.round((float)width * 0.02F), Math.round((float)height * 0.58F), Math.round((float)height * 0.63F), 9079434, false);
            drawFit(g, nextCjk, base, Math.round((float)height * 0.15F), Math.round((float)width * 0.22F), Math.round((float)width * 0.78F), Math.round((float)height * 0.48F), Math.round((float)height * 0.57F), 1710618, false);
            drawFit(g, nextEn, base.deriveFont(0, 100.0F), Math.round((float)height * 0.08F), Math.round((float)width * 0.22F), Math.round((float)width * 0.78F), Math.round((float)height * 0.57F), Math.round((float)height * 0.62F), 1710618, false);
            drawFit(g, "\u4e0a\u4e00\u7ad9", base, Math.round((float)height * 0.075F), Math.round((float)width * 0.14F), Math.round((float)width * 0.01F), Math.round((float)height * 0.8F), Math.round((float)height * 0.88F), 9079434, true);
            drawFit(g, "Previous Station", base.deriveFont(0, 100.0F), Math.round((float)height * 0.055F), Math.round((float)width * 0.2F), Math.round((float)width * 0.01F), Math.round((float)height * 0.88F), Math.round((float)height * 0.94F), 9079434, true);
            drawFit(g, "\u4e0b\u4e00\u7ad9", base, Math.round((float)height * 0.075F), Math.round((float)width * 0.14F), Math.round((float)width * 0.85F), Math.round((float)height * 0.8F), Math.round((float)height * 0.88F), 1710618, true);
            drawFit(g, "Next Station", base.deriveFont(0, 100.0F), Math.round((float)height * 0.055F), Math.round((float)width * 0.2F), Math.round((float)width * 0.79F), Math.round((float)height * 0.88F), Math.round((float)height * 0.94F), 1710618, true);
         } finally {
            g.dispose();
         }

         return image;
      }
   }

   private static void drawFit(Graphics2D g, String text, Font base, int maxSize, int boxWidth, int boxLeft, int boxTop, int boxBottom, int rgb, boolean centered) {
      if (text != null && !text.trim().isEmpty()) {
         float size = (float)maxSize;
         int textWidth = g.getFontMetrics(base.deriveFont(size)).stringWidth(text);
         if (textWidth > 0 && textWidth > boxWidth) {
            size = Math.max(5.0F, size * (float)boxWidth / (float)textWidth);
         }

         Font font = base.deriveFont(size);
         FontMetrics fm = g.getFontMetrics(font);
         int h = boxBottom - boxTop;
         if (fm.getHeight() > h) {
            size = Math.max(5.0F, size * (float)h / (float)fm.getHeight());
         }

         Font fit = base.deriveFont(size);
         FontMetrics fitFm = g.getFontMetrics(fit);
         int w = fitFm.stringWidth(text);
         int x = centered ? boxLeft + (boxWidth - w) / 2 : boxLeft;
         g.setFont(fit);
         g.setColor(new Color(rgb));
         g.drawString(text, x, boxTop + (h + fitFm.getAscent() - fitFm.getDescent()) / 2);
      }
   }
}
