package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

public final class ShenzhenDirectionPanel {
   public static final int IMG_HEIGHT = 256;
   public static final int MAX_WIDTH = 8192;
   private static final float PAD_RATIO = 0.055F;
   private static final int TEXT_DARK = 1710618;
   private static final int TEXT_GRAY = 9079434;
   private static final int LINE_GRAY = 11579568;
   private static final int DOT_RED = 14687003;

   private ShenzhenDirectionPanel() {
   }

   public static BufferedImage paint(String curCjk, String curEn, String prevCjk, String prevEn, String nextCjk, String nextEn, int lineRgb, int direction, float aspectRatio) {
      return paint(curCjk, curEn, prevCjk, prevEn, nextCjk, nextEn, lineRgb, direction, aspectRatio, false);
   }

   public static BufferedImage paint(String curCjk, String curEn, String prevCjk, String prevEn, String nextCjk, String nextEn, int lineRgb, int direction, float aspectRatio, boolean transparent) {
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
            if (!transparent) {
               g.setColor(Color.WHITE);
               g.fillRect(0, 0, width, height);
            }

            int lineY = Math.round((float)height * 0.72F);
            int stroke = Math.max(2, Math.round((float)height * 0.028F));
            int leftX = Math.round((float)width * 0.115F);
            int rightX = Math.round((float)width * 0.885F);
            int midX = width / 2;
            int radius = Math.max(3, Math.round((float)height * 0.038F));
            int dir = direction & 3;
            boolean arrowLeft = dir == 1 || dir == 3;
            boolean arrowRight = dir == 2 || dir == 3;
            boolean mirrored = dir == 1;
            Color lineColor = new Color(lineRgb >> 16 & 255, lineRgb >> 8 & 255, lineRgb & 255);
            float arrowT = Math.max(2.0F, (float)stroke);
            float arrowSpan = arrowT * 2.0F;
            int arrowNotch = Math.round(ChevronArrow.notchInset(arrowT));
            int arrowClear = 0;
            int rightTip = rightX - radius - 0;
            int leftTip = leftX + radius + 0;
            int lineLeft = arrowLeft ? leftTip + arrowNotch : leftX + radius;
            int lineRight = arrowRight ? rightTip - arrowNotch : rightX - radius;
            g.setStroke(new BasicStroke((float)stroke, 0, 0));
            int bandLeft = dir == 2 ? 11579568 : lineRgb;
            int bandRight = dir == 1 ? 11579568 : lineRgb;
            if (bandLeft == bandRight) {
               g.setColor(new Color(lineRgb));
               g.drawLine(lineLeft, lineY, lineRight, lineY);
            } else {
               g.setColor(new Color(bandLeft));
               g.drawLine(lineLeft, lineY, midX, lineY);
               g.setColor(new Color(bandRight));
               g.drawLine(midX, lineY, lineRight, lineY);
            }

            if (arrowLeft) {
               ChevronArrow.paint(g, lineColor, (float)lineLeft, (float)leftTip, (float)lineY, arrowT, arrowSpan, false);
            }

            if (arrowRight) {
               ChevronArrow.paint(g, lineColor, (float)lineRight, (float)rightTip, (float)lineY, arrowT, arrowSpan, true);
            }

            g.setStroke(new BasicStroke(Math.max(2.0F, (float)stroke / 2.0F)));
            int nextCircleX = mirrored ? leftX : rightX;
            int prevCircleX = mirrored ? rightX : leftX;
            g.setColor(dir != 0 && dir != 3 ? new Color(11579568) : lineColor);
            g.drawOval(prevCircleX - radius, lineY - radius, radius * 2, radius * 2);
            g.setColor(lineColor);
            g.drawOval(nextCircleX - radius, lineY - radius, radius * 2, radius * 2);
            g.setColor(new Color(14687003));
            g.fillOval(midX - radius, lineY - radius, radius * 2, radius * 2);
            Font base = XiamenStripPainter.font().deriveFont(1, 100.0F);
            Font basePlain = XiamenStripPainter.font().deriveFont(0, 100.0F);
            drawFit(g, curCjk, base, (float)height * 0.34F, (float)width * 0.42F, (float)width * 0.29F, (float)height * 0.17F, (float)height * 0.47F, 1710618, true);
            drawFit(g, curEn, basePlain, (float)height * 0.13F, (float)width * 0.36F, (float)width * 0.32F, (float)height * 0.47F, (float)height * 0.57F, 1710618, true);
            String leftCjk = mirrored ? nextCjk : prevCjk;
            String leftEn = mirrored ? nextEn : prevEn;
            int leftRgb = mirrored ? 1710618 : 9079434;
            String rightCjk = mirrored ? prevCjk : nextCjk;
            String rightEn = mirrored ? prevEn : nextEn;
            int rightRgb = mirrored ? 9079434 : 1710618;
            drawFit(g, leftCjk, base, (float)height * 0.16F, (float)width * 0.26F, (float)leftX - (float)width * 0.13F + (float)width * 0.035F, (float)height * 0.42F, (float)height * 0.52F, leftRgb, true);
            drawFit(g, leftEn, basePlain, (float)height * 0.085F, (float)width * 0.24F, (float)leftX - (float)width * 0.12F + (float)width * 0.035F, (float)height * 0.52F, (float)height * 0.59F, leftRgb, true);
            drawFit(g, rightCjk, base, (float)height * 0.175F, (float)width * 0.26F, (float)rightX - (float)width * 0.13F - (float)width * 0.035F, (float)height * 0.4F, (float)height * 0.51F, rightRgb, true);
            drawFit(g, rightEn, basePlain, (float)height * 0.09F, (float)width * 0.24F, (float)rightX - (float)width * 0.12F - (float)width * 0.035F, (float)height * 0.51F, (float)height * 0.58F, rightRgb, true);
            drawFit(g, mirrored ? "\u4e0b\u4e00\u7ad9" : "\u4e0a\u4e00\u7ad9", base, (float)height * 0.075F, (float)width * 0.16F, (float)leftX - (float)width * 0.08F, (float)height * 0.8F, (float)height * 0.875F, leftRgb, true);
            drawFit(g, mirrored ? "Next Station" : "Previous Station", basePlain, (float)height * 0.052F, (float)width * 0.2F, (float)leftX - (float)width * 0.1F, (float)height * 0.875F, (float)height * 0.94F, leftRgb, true);
            drawFit(g, mirrored ? "\u4e0a\u4e00\u7ad9" : "\u4e0b\u4e00\u7ad9", base, (float)height * 0.075F, (float)width * 0.16F, (float)rightX - (float)width * 0.08F, (float)height * 0.8F, (float)height * 0.875F, rightRgb, true);
            drawFit(g, mirrored ? "Previous Station" : "Next Station", basePlain, (float)height * 0.052F, (float)width * 0.2F, (float)rightX - (float)width * 0.1F, (float)height * 0.875F, (float)height * 0.94F, rightRgb, true);
         } finally {
            g.dispose();
         }

         return image;
      }
   }

   private static void drawFit(Graphics2D g, String text, Font base, float maxSize, float boxWidth, float boxLeft, float boxTop, float boxBottom, int rgb, boolean centered) {
      if (text != null && !text.trim().isEmpty()) {
         float size = Math.max(5.0F, maxSize);
         int textWidth = g.getFontMetrics(base.deriveFont(size)).stringWidth(text);
         if (textWidth > 0 && (float)textWidth > boxWidth) {
            size = Math.max(5.0F, size * boxWidth / (float)textWidth);
         }

         FontMetrics fm = g.getFontMetrics(base.deriveFont(size));
         float boxHeight = boxBottom - boxTop;
         if ((float)fm.getHeight() > boxHeight) {
            size = Math.max(5.0F, size * boxHeight / (float)fm.getHeight());
         }

         Font font = base.deriveFont(size);
         FontMetrics fit = g.getFontMetrics(font);
         int w = fit.stringWidth(text);
         int x = Math.round(centered ? boxLeft + (boxWidth - (float)w) / 2.0F : boxLeft);
         int y = Math.round(boxTop + (boxHeight + (float)fit.getAscent() - (float)fit.getDescent()) / 2.0F);
         g.setFont(font);
         g.setColor(new Color(rgb));
         g.drawString(text, x, y);
      }
   }
}
