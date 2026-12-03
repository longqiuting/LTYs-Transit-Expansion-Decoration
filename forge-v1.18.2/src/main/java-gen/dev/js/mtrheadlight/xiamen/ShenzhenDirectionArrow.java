package dev.js.mtrheadlight.xiamen;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

public final class ShenzhenDirectionArrow {
   public static final int IMG_HEIGHT = 256;
   public static final int MAX_WIDTH = 8192;
   private static final int TEXT_DARK = 1118481;
   private static final int TEXT_GRAY = 3815994;
   public static final float MARGIN_LEFT = 0.06F;
   public static final float MARGIN_RIGHT = 0.05F;
   public static final float CJK_RATIO = 0.4F;
   public static final float EN_RATIO = 0.28F;
   public static final float BADGE_RATIO = 0.55F;
   public static final float BADGE_NUMBER_RATIO = 0.62F;
   public static final float BADGE_SIDE_RATIO = 0.23F;
   public static final float ARROW_HEIGHT_RATIO = 0.9F;
   public static final float ARROW_THICK_RATIO = 0.16F;
   public static final float ARROW_LEN_RATIO = 1.1F;

   private ShenzhenDirectionArrow() {
   }

   public static float arrowLength(float textSize) {
      return textSize * 0.9F * 1.1F;
   }

   public static BufferedImage paint(String terminalCjk, String terminalEn, int lineRgb, String lineNumber, int direction, float aspectRatio) {
      return paint(terminalCjk, terminalEn, lineRgb, lineNumber, direction, aspectRatio, false);
   }

   public static BufferedImage paint(String terminalCjk, String terminalEn, int lineRgb, String lineNumber, int direction, float aspectRatio, boolean transparent) {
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
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            if (!transparent) {
               g.setColor(Color.WHITE);
               g.fillRect(0, 0, width, height);
            }

            Color lineColor = new Color(lineRgb >> 16 & 255, lineRgb >> 8 & 255, lineRgb & 255);
            int dir = direction & 3;
            boolean arrowLeft = dir == 1 || dir == 3;
            boolean arrowRight = dir == 2 || dir == 3;
            boolean mirrored = dir == 1;
            float h = (float)height;
            float ml = h * 0.06F;
            float mr = h * 0.05F;
            float gapText = h * 0.045F;
            float gapBadge = h * 0.05F;
            String number = lineNumber == null ? "" : lineNumber.trim();
            String cjk = terminalCjk == null ? "" : terminalCjk.trim();
            String en = terminalEn == null ? "" : terminalEn.trim();
            String line1 = cjk.isEmpty() ? "\u5f80 \u7ec8\u70b9\u7ad9" : "\u5f80" + cjk;
            String line2 = en.isEmpty() ? "" : "To " + en;
            Font cjkBase = XiamenStripPainter.font().deriveFont(1, 100.0F);
            Font enBase = XiamenStripPainter.font().deriveFont(0, 100.0F);
            boolean groupArrow = mirrored ? arrowLeft : arrowRight;
            boolean fixedLeftArrow = arrowLeft && !mirrored;
            float cjkSize = h * 0.4F;
            float badgeH = h * 0.55F;
            float arrowLen = arrowLength(cjkSize);
            float avail = Math.max(16.0F, (float)width - ml - mr);
            float textW = 0.0F;
            float badgeW = 0.0F;
            float lead = 0.0F;
            float groupW = 0.0F;

            for(int iter = 0; iter < 4; ++iter) {
               Font cjkFont = cjkBase.deriveFont(cjkSize);
               Font enFont = enBase.deriveFont(cjkSize * 0.28F);
               float cjkW = textWidth(g, cjkFont, line1);
               float enW = line2.isEmpty() ? 0.0F : textWidth(g, enFont, line2);
               textW = Math.max(cjkW, enW);
               badgeW = number.isEmpty() ? 0.0F : badgeWidth(g, badgeH, number);
               arrowLen = arrowLength(cjkSize);
               lead = fixedLeftArrow ? arrowLen + gapBadge : 0.0F;
               groupW = lead + textW + (badgeW > 0.0F ? gapText + badgeW : 0.0F) + (groupArrow ? gapBadge + arrowLen : 0.0F);
               if (groupW <= avail) {
                  break;
               }

               float k = avail / groupW;
               cjkSize = Math.max(6.0F, cjkSize * k);
               badgeH = Math.max(8.0F, badgeH * k);
            }

            Font cjkFont = cjkBase.deriveFont(cjkSize);
            Font enFont = enBase.deriveFont(cjkSize * 0.28F);
            FontMetrics cjkFm = g.getFontMetrics(cjkFont);
            FontMetrics enFm = g.getFontMetrics(enFont);
            textW = (float)Math.max(cjkFm.stringWidth(line1), line2.isEmpty() ? 0 : enFm.stringWidth(line2));
            float groupX = ml + Math.max(0.0F, (avail - groupW) * 0.42F);
            float cy = h * 0.5F;
            float totalTextH = (float)cjkFm.getHeight() + (float)enFm.getHeight() * 0.92F;
            float textTop = cy - totalTextH / 2.0F;
            float line1Baseline = textTop + (float)cjkFm.getAscent();
            float line2Baseline = textTop + (float)cjkFm.getHeight() * 0.92F + (float)enFm.getAscent();
            float inkBottom = line2.isEmpty() ? line1Baseline + (float)cjkFm.getDescent() : line2Baseline + (float)enFm.getDescent();
            float textCenterY = (line1Baseline - (float)cjkFm.getAscent() + inkBottom) / 2.0F;
            float textLeft;
            float textRight;
            float badgeX;
            float arrowX;
            if (mirrored) {
               arrowX = groupX;
               badgeX = groupX + arrowLen + gapBadge;
               textRight = groupX + groupW;
               textLeft = textRight - textW;
            } else {
               textLeft = groupX + lead;
               textRight = textLeft + textW;
               badgeX = badgeW > 0.0F ? textRight + gapText : textRight;
               arrowX = badgeX + badgeW + (groupArrow ? gapBadge : 0.0F);
            }

            if (fixedLeftArrow) {
               drawArrow(g, Color.BLACK, groupX, textCenterY, cjkSize, false);
            }

            if (arrowRight && !mirrored) {
               drawArrow(g, Color.BLACK, arrowX, textCenterY, cjkSize, true);
            }

            if (mirrored && arrowLeft) {
               drawArrow(g, Color.BLACK, arrowX, textCenterY, cjkSize, false);
            }

            float cjkW = (float)cjkFm.stringWidth(line1);
            float cjkX = mirrored ? textRight - cjkW : textLeft;
            g.setColor(new Color(1118481));
            g.setFont(cjkFont);
            g.drawString(line1, cjkX, line1Baseline);
            if (!line2.isEmpty()) {
               g.setColor(new Color(3815994));
               g.setFont(enFont);
               float enW = (float)enFm.stringWidth(line2);
               g.drawString(line2, cjkX + (cjkW - enW) / 2.0F, line2Baseline);
            }

            if (badgeW > 0.0F) {
               drawBadge(g, lineColor, badgeX, cy - badgeH / 2.0F, badgeH, number);
            }
         } finally {
            g.dispose();
         }

         return image;
      }
   }

   private static float badgeWidth(Graphics2D g, float badgeH, String number) {
      Font numFont = XiamenStripPainter.font().deriveFont(1, badgeH * 0.62F);
      Font sideFont = XiamenStripPainter.font().deriveFont(0, badgeH * 0.23F);
      float numW = textWidth(g, numFont, number);
      float sideW = Math.max(textWidth(g, sideFont, "\u53f7\u7ebf"), textWidth(g, sideFont, "Line " + number));
      float pad = badgeH * 0.16F;
      float inner = badgeH * 0.12F;
      return pad + numW + inner + sideW + pad;
   }

   private static void drawBadge(Graphics2D g, Color lineColor, float x, float y, float badgeH, String number) {
      float radius = badgeH * 0.3F;
      g.setColor(lineColor);
      g.fill(new RoundRectangle2D.Float(x, y, badgeWidth(g, badgeH, number), badgeH, radius, radius));
      Font numFont = XiamenStripPainter.font().deriveFont(1, badgeH * 0.62F);
      Font sideFont = XiamenStripPainter.font().deriveFont(0, badgeH * 0.23F);
      FontMetrics numFm = g.getFontMetrics(numFont);
      FontMetrics sideFm = g.getFontMetrics(sideFont);
      float pad = badgeH * 0.16F;
      float numW = (float)numFm.stringWidth(number);
      float sideX = x + pad + numW + badgeH * 0.12F;
      g.setColor(Color.WHITE);
      g.setFont(numFont);
      g.drawString(number, x + pad, y + (badgeH + (float)numFm.getAscent() - (float)numFm.getDescent()) / 2.0F);
      g.setFont(sideFont);
      float half = badgeH * 0.5F;
      g.drawString("\u53f7\u7ebf", sideX, y + half * 0.6F + (float)(sideFm.getAscent() - sideFm.getDescent()) / 2.0F);
      g.drawString("Line " + number, sideX, y + half * 1.4F + (float)(sideFm.getAscent() - sideFm.getDescent()) / 2.0F);
   }

   private static float textWidth(Graphics2D g, Font font, String text) {
      return text != null && !text.isEmpty() ? (float)g.getFontMetrics(font).stringWidth(text) : 0.0F;
   }

   static void drawArrow(Graphics2D g, Color color, float x, float cy, float textSize, boolean rightward) {
      float len = arrowLength(textSize);
      float arrowH = textSize * 0.9F;
      float tipX = rightward ? x + len : x;
      ChevronArrow.paintStandalone(g, color, tipX, cy, arrowH, 0.16F, 1.1F, rightward);
   }
}
