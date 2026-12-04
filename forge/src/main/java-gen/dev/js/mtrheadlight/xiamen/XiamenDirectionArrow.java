package dev.js.mtrheadlight.xiamen;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

public final class XiamenDirectionArrow {
   public static final int IMG_HEIGHT = 256;
   public static final int MAX_WIDTH = 8192;
   private static final int TEXT_DARK = 1118481;
   public static final float MARGIN_LEFT = 0.06F;
   public static final float MARGIN_RIGHT = 0.05F;
   public static final float CJK_RATIO = 0.3F;
   public static final float EN_RATIO = 0.14F;
   public static final float ARROW_LEN_RATIO = 1.1F;

   private XiamenDirectionArrow() {
   }

   public static BufferedImage paint(String terminalCjk, String terminalEn, String nextCjk, String nextEn, int lineRgb, int direction, float aspectRatio) {
      return paint(terminalCjk, terminalEn, nextCjk, nextEn, lineRgb, direction, aspectRatio, false);
   }

   public static BufferedImage paint(String terminalCjk, String terminalEn, String nextCjk, String nextEn, int lineRgb, int direction, float aspectRatio, boolean transparent) {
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

            int dir = direction & 3;
            boolean arrowLeft = dir == 1 || dir == 3;
            boolean arrowRight = dir == 2 || dir == 3;
            boolean mirrored = dir == 1;
            float h = (float)height;
            float ml = h * 0.06F;
            float mr = h * 0.05F;
            float gapBadge = h * 0.05F;
            float gapMin = h * 0.05F;
            String next = nextCjk == null ? "" : nextCjk.trim();
            String nextEnText = nextEn == null ? "" : nextEn.trim();
            String terminal = terminalCjk == null ? "" : terminalCjk.trim();
            String terminalEnText = terminalEn == null ? "" : terminalEn.trim();
            String nextLine1 = next.isEmpty() ? "\u4e0b\u4e00\u7ad9" : "\u4e0b\u4e00\u7ad9\uff1a" + next;
            String nextLine2 = nextEnText.isEmpty() ? "" : "Next station\uff1a" + nextEnText;
            String dirLine1 = terminal.isEmpty() ? "\u7ec8\u70b9\u7ad9\u65b9\u5411" : terminal + "\u65b9\u5411";
            String dirLine2 = terminalEnText.isEmpty() ? "" : "To " + terminalEnText;
            String leftLine1 = mirrored ? dirLine1 : nextLine1;
            String leftLine2 = mirrored ? dirLine2 : nextLine2;
            String rightLine1 = mirrored ? nextLine1 : dirLine1;
            String rightLine2 = mirrored ? nextLine2 : dirLine2;
            Font cjkBase = XiamenStripPainter.font().deriveFont(1, 100.0F);
            Font enBase = XiamenStripPainter.font().deriveFont(0, 100.0F);
            float cjkSize = h * 0.3F;
            float enSize = h * 0.14F;
            float arrowLen = ShenzhenDirectionArrow.arrowLength(cjkSize);
            int arrows = (arrowLeft ? 1 : 0) + (arrowRight ? 1 : 0);
            float avail = Math.max(16.0F, (float)width - ml - mr - (float)arrows * (gapBadge + arrowLen));
            float leftW = 0.0F;
            float rightW = 0.0F;

            for(int iter = 0; iter < 4; ++iter) {
               Font cjkFont = cjkBase.deriveFont(cjkSize);
               Font enFont = enBase.deriveFont(enSize);
               leftW = Math.max(textWidth(g, cjkFont, leftLine1), textWidth(g, enFont, leftLine2));
               rightW = Math.max(textWidth(g, cjkFont, rightLine1), textWidth(g, enFont, rightLine2));
               float total = leftW + gapMin + rightW;
               if (total <= avail) {
                  break;
               }

               float k = avail / total;
               cjkSize = Math.max(6.0F, cjkSize * k);
               enSize = Math.max(4.0F, enSize * k);
            }

            arrowLen = ShenzhenDirectionArrow.arrowLength(cjkSize);
            Font cjkFont = cjkBase.deriveFont(cjkSize);
            Font enFont = enBase.deriveFont(enSize);
            FontMetrics cjkFm = g.getFontMetrics(cjkFont);
            FontMetrics enFm = g.getFontMetrics(enFont);
            float contentLeft = ml + (arrowLeft ? gapBadge + arrowLen : 0.0F);
            float contentRight = (float)width - mr - (arrowRight ? gapBadge + arrowLen : 0.0F);
            float totalTextH = (float)cjkFm.getHeight() + (float)enFm.getHeight() * 0.92F;
            float top = h * 0.5F - totalTextH / 2.0F;
            float line1Baseline = top + (float)cjkFm.getAscent();
            float line2Baseline = top + (float)cjkFm.getHeight() * 0.92F + (float)enFm.getAscent();
            float inkBottom = rightLine2.isEmpty() && leftLine2.isEmpty() ? line1Baseline + (float)cjkFm.getDescent() : line2Baseline + (float)enFm.getDescent();
            float textCenterY = (top + inkBottom) / 2.0F;
            if (arrowLeft) {
               ShenzhenDirectionArrow.drawArrow(g, Color.BLACK, ml, textCenterY, cjkSize, false);
            }

            if (arrowRight) {
               ShenzhenDirectionArrow.drawArrow(g, Color.BLACK, contentRight + gapBadge, textCenterY, cjkSize, true);
            }

            drawBlock(g, cjkFont, cjkFm, enFont, enFm, leftLine1, leftLine2, contentLeft, true, line1Baseline, line2Baseline);
            drawBlock(g, cjkFont, cjkFm, enFont, enFm, rightLine1, rightLine2, contentRight, false, line1Baseline, line2Baseline);
         } finally {
            g.dispose();
         }

         return image;
      }
   }

   private static void drawBlock(Graphics2D g, Font cjkFont, FontMetrics cjkFm, Font enFont, FontMetrics enFm, String line1, String line2, float edge, boolean leftAligned, float line1Baseline, float line2Baseline) {
      float w1 = (float)cjkFm.stringWidth(line1);
      float x1 = leftAligned ? edge : edge - w1;
      g.setColor(new Color(1118481));
      g.setFont(cjkFont);
      g.drawString(line1, x1, line1Baseline);
      if (line2 != null && !line2.isEmpty()) {
         float w2 = (float)enFm.stringWidth(line2);
         float x2 = leftAligned ? edge : edge - w2;
         g.setFont(enFont);
         g.drawString(line2, x2, line2Baseline);
      }

   }

   private static float textWidth(Graphics2D g, Font font, String text) {
      return text != null && !text.isEmpty() ? (float)g.getFontMetrics(font).stringWidth(text) : 0.0F;
   }
}
