package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D.Float;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;

public final class ShenzhenRouteMap {
   public static final int IMG_HEIGHT = 320;
   public static final int MAX_WIDTH = 8192;
   private static final int TEXT_DARK = 1710618;
   private static final int TEXT_GRAY = 7237230;
   private static final int PASSED_GRAY = 11579568;
   private static final int DOT_RED = 14687003;
   private static final float NO_NUM_MAX_W_RATIO = 0.22F;
   private static final AtomicBoolean BADGE_LOGGED = new AtomicBoolean();

   private ShenzhenRouteMap() {
   }

   public static BufferedImage paint(String[] cjk, String[] en, int current, int lineRgb, XiamenStripPainter.Interchange[] interchanges, int direction, float aspectRatio) {
      return paint(cjk, en, current, lineRgb, interchanges, direction, aspectRatio, false);
   }

   public static BufferedImage paint(String[] cjk, String[] en, int current, int lineRgb, XiamenStripPainter.Interchange[] interchanges, int direction, float aspectRatio, boolean transparent) {
      if (cjk != null && cjk.length >= 2 && aspectRatio > 0.05F) {
         int height = 320;
         int width = Math.max(height, Math.round((float)height * aspectRatio));
         if (width > 8192) {
            height = Math.max(64, Math.round((float)height * 8192.0F / (float)width));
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

            int n = cjk.length;
            int pad = Math.max(6, Math.round((float)width * 0.045F));
            int bandY = Math.round((float)height * 0.6F);
            int thick = Math.max(3, Math.round((float)height * 0.042F));
            int radius = Math.max(4, Math.round((float)height * 0.046F));
            Color lineColor = new Color(lineRgb >> 16 & 255, lineRgb >> 8 & 255, lineRgb & 255);
            int dir = direction & 3;
            boolean mirrored = dir == 1;
            boolean showPassed = dir == 1 || dir == 2;
            boolean arrowLeft = dir == 1 || dir == 3;
            boolean arrowRight = dir == 2 || dir == 3;
            int fromX = pad + radius;
            int toX = width - pad - radius;
            float step = (float)(toX - fromX) / (float)(n - 1);
            int[] xs = new int[n];

            for(int i = 0; i < n; ++i) {
               int logical = mirrored ? n - 1 - i : i;
               xs[logical] = Math.round((float)fromX + step * (float)i);
            }

            float arrowT = Math.max(2.0F, (float)thick);
            float arrowSpan = arrowT * 1.7F;
            int arrowNotch = Math.round(ChevronArrow.notchInset(arrowT));
            int leftCx = xs[minIndex(xs)];
            int rightCx = xs[maxIndex(xs)];
            int leftTipX = leftCx + radius + 2;
            int rightTipX = rightCx - radius - 2;
            int lineLeft = arrowLeft ? leftTipX + arrowNotch : leftCx;
            int lineRight = arrowRight ? rightTipX - arrowNotch : rightCx;
            g.setStroke(new BasicStroke((float)thick, 0, 0));
            int curX = xs[current];
            if (!showPassed) {
               g.setColor(lineColor);
               g.drawLine(lineLeft, bandY, lineRight, bandY);
            } else if (mirrored) {
               g.setColor(new Color(11579568));
               g.drawLine(curX, bandY, lineRight, bandY);
               g.setColor(lineColor);
               g.drawLine(lineLeft, bandY, curX, bandY);
            } else {
               g.setColor(new Color(11579568));
               g.drawLine(lineLeft, bandY, curX, bandY);
               g.setColor(lineColor);
               g.drawLine(curX, bandY, lineRight, bandY);
            }

            if (arrowLeft) {
               drawChevron(g, lineColor, (float)lineLeft, leftTipX, bandY, arrowT, arrowSpan, false);
            }

            if (arrowRight) {
               drawChevron(g, lineColor, (float)lineRight, rightTipX, bandY, arrowT, arrowSpan, true);
            }

            for(int i = 0; i < n; ++i) {
               int cx = xs[i];
               g.setColor(Color.WHITE);
               g.fillOval(cx - radius, bandY - radius, radius * 2, radius * 2);
               if (i == current) {
                  int dot = radius + Math.max(1, Math.round((float)thick * 0.3F));
                  g.setColor(new Color(14687003));
                  g.fillOval(cx - dot, bandY - dot, dot * 2, dot * 2);
               }

               boolean ringPassed = showPassed && i < current;
               g.setColor(ringPassed ? new Color(11579568) : lineColor);
               g.setStroke(new BasicStroke(Math.max(2.0F, (float)thick * 0.55F)));
               g.drawOval(cx - radius, bandY - radius, radius * 2, radius * 2);
            }

            if (interchanges != null) {
               Map<Integer, List<XiamenStripPainter.Interchange>> byStation = new TreeMap();

               for(XiamenStripPainter.Interchange swap : interchanges) {
                  if (swap != null && swap.stationIndex >= 0 && swap.stationIndex < n) {
                     ((List)byStation.computeIfAbsent(swap.stationIndex, (k) -> new ArrayList())).add(swap);
                  }
               }

               for(Entry<Integer, List<XiamenStripPainter.Interchange>> entry : byStation.entrySet()) {
                  int idx = entry.getKey();
                  boolean swapPassed = showPassed && idx < current;
                  drawInterchangeRow(g, xs[idx], bandY, radius, (List)entry.getValue(), height, width, swapPassed ? new Color(11579568) : lineColor, swapPassed);
               }
            }

            drawNames(g, xs, cjk, en, bandY - radius - Math.round((float)height * 0.12F), height, current, showPassed);
         } finally {
            g.dispose();
         }

         return image;
      } else {
         return null;
      }
   }

   private static void drawInterchangeRow(Graphics2D g, int cx, int bandY, int radius, List<XiamenStripPainter.Interchange> swaps, int height, int imageWidth, Color lineColor, boolean passed) {
      int count = swaps.size();
      int plateY = bandY + radius + Math.round((float)height * 0.075F);
      int avail = Math.max(10, height - plateY - Math.max(2, Math.round((float)height * 0.02F)));
      int boxH = Math.max(9, Math.round((float)height * 0.082F));

      int gapV;
      for(gapV = Math.round((float)boxH * 0.26F); count > 0 && count * boxH + (count - 1) * gapV > avail && boxH > 8; gapV = Math.round((float)boxH * 0.26F)) {
         --boxH;
      }

      int tipY = plateY - 1;
      int baseY = bandY + radius - 1;
      int halfW = Math.max(3, Math.round((float)radius * 0.55F));
      int taperY = tipY - Math.round((float)(tipY - baseY) * 0.38F);
      g.setColor(lineColor);
      g.fillRect(cx - halfW, baseY, halfW * 2, taperY - baseY);
      g.fillPolygon(new int[]{cx, cx - halfW, cx + halfW}, new int[]{tipY, taperY, taperY}, 3);
      int maxBadgeW = Math.max(boxH * 3, Math.round((float)imageWidth * 0.22F));
      logBadgesOnce(swaps, imageWidth);

      for(int i = 0; i < swaps.size(); ++i) {
         int y = plateY + i * (boxH + gapV);
         drawBadge(g, cx, y, boxH, (XiamenStripPainter.Interchange)swaps.get(i), maxBadgeW, passed);
      }

   }

   private static int drawBadge(Graphics2D g, int cx, int y, int boxH, XiamenStripPainter.Interchange swap, int maxBadgeW, boolean passed) {
      String number = digitsOnly(swap.number);
      boolean digits = !number.isEmpty();
      String lead = digits ? number : shortLineName(swap.name);
      String sub = digits ? "\u53f7\u7ebf" : "";
      String sub2 = digits ? "Line " + number : (swap.en == null ? "" : swap.en.trim());
      if (lead.isEmpty() && sub2.isEmpty()) {
         return 0;
      } else {
         int padX = Math.max(2, Math.round((float)boxH * 0.2F));
         int gap = Math.max(1, Math.round((float)boxH * 0.1F));
         float leadBase = (float)boxH * (digits ? 0.74F : 0.4F);
         float subBase = (float)boxH * (digits ? 0.3F : 0.28F);
         float sub2Base = (float)boxH * (digits ? 0.24F : 0.28F);
         float scale = 1.0F;
         Font leadFont = null;
         Font subFont = null;
         Font sub2Font = null;
         int leadW = 0;
         int subW = 0;
         int sub2W = 0;
         int needW = 0;

         for(int attempt = 0; attempt <= 16; ++attempt) {
            leadFont = XiamenStripPainter.font().deriveFont(1, Math.max(5.0F, leadBase * scale));
            subFont = XiamenStripPainter.font().deriveFont(0, Math.max(4.5F, subBase * scale));
            sub2Font = XiamenStripPainter.font().deriveFont(0, Math.max(4.5F, sub2Base * scale));
            leadW = lead.isEmpty() ? 0 : g.getFontMetrics(leadFont).stringWidth(lead);
            subW = sub.isEmpty() ? 0 : g.getFontMetrics(subFont).stringWidth(sub);
            sub2W = sub2.isEmpty() ? 0 : g.getFontMetrics(sub2Font).stringWidth(sub2);
            needW = digits ? leadW + gap + Math.max(subW, sub2W) + padX * 2 : Math.max(leadW, sub2W) + padX * 2;
            if (needW <= maxBadgeW || attempt == 16) {
               break;
            }

            scale *= 0.9F;
         }

         if (needW > maxBadgeW) {
            int room = Math.max(6, maxBadgeW - padX * 2);
            if (digits) {
               sub2 = fitToWidth(g, sub2Font, sub2, Math.max(6, room - leadW - gap));
               sub2W = g.getFontMetrics(sub2Font).stringWidth(sub2);
               needW = leadW + gap + Math.max(subW, sub2W) + padX * 2;
            } else if (leadW >= sub2W) {
               lead = fitToWidth(g, leadFont, lead, room);
               leadW = g.getFontMetrics(leadFont).stringWidth(lead);
               needW = Math.max(leadW, sub2W) + padX * 2;
            } else {
               sub2 = fitToWidth(g, sub2Font, sub2, room);
               sub2W = g.getFontMetrics(sub2Font).stringWidth(sub2);
               needW = Math.max(leadW, sub2W) + padX * 2;
            }
         }

         int boxW = Math.min(maxBadgeW, Math.max(boxH, needW));
         int x = cx - boxW / 2;
         int rgb = passed ? 11579568 : swap.rgb;
         g.setColor(new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255));
         g.fill(new Float((float)x, (float)y, (float)boxW, (float)boxH, (float)Math.min(boxW, boxH) * 0.3F, (float)Math.min(boxW, boxH) * 0.3F));
         g.setColor(Color.WHITE);
         if (digits) {
            FontMetrics lfm = g.getFontMetrics(leadFont);
            g.setFont(leadFont);
            g.drawString(lead, (float)(x + padX), (float)y + (float)(boxH + lfm.getAscent() - lfm.getDescent()) / 2.0F);
            int textX = x + padX + leadW + gap;
            g.setFont(subFont);
            FontMetrics sfm = g.getFontMetrics(subFont);
            g.drawString(sub, (float)textX, (float)y + (float)boxH * 0.34F + (float)(sfm.getAscent() - sfm.getDescent()) / 2.0F);
            g.setFont(sub2Font);
            FontMetrics s2fm = g.getFontMetrics(sub2Font);
            g.drawString(sub2, (float)textX, (float)y + (float)boxH * 0.74F + (float)(s2fm.getAscent() - s2fm.getDescent()) / 2.0F);
         } else {
            boolean twoLines = !lead.isEmpty() && !sub2.isEmpty();
            if (!lead.isEmpty()) {
               drawCenteredLine(g, leadFont, lead, cx, (float)y + (float)boxH * (twoLines ? 0.34F : 0.5F));
            }

            if (!sub2.isEmpty()) {
               drawCenteredLine(g, sub2Font, sub2, cx, (float)y + (float)boxH * (lead.isEmpty() ? 0.5F : 0.74F));
            }
         }

         return boxW;
      }
   }

   private static void drawCenteredLine(Graphics2D g, Font font, String text, int cx, float cy) {
      g.setFont(font);
      FontMetrics fm = g.getFontMetrics(font);
      int tw = fm.stringWidth(text);
      g.drawString(text, (float)cx - (float)tw / 2.0F, cy + (float)(fm.getAscent() - fm.getDescent()) / 2.0F);
   }

   private static String digitsOnly(String raw) {
      String text = raw == null ? "" : raw.trim();
      if (text.isEmpty()) {
         return "";
      } else {
         for(int i = 0; i < text.length(); ++i) {
            char c = text.charAt(i);
            if (c < '0' || c > '9') {
               return "";
            }
         }

         return text;
      }
   }

   private static void logBadgesOnce(List<XiamenStripPainter.Interchange> swaps, int imageWidth) {
      if (swaps != null && BADGE_LOGGED.compareAndSet(false, true)) {
         StringBuilder sb = (new StringBuilder("[lte][sz-badge] imgW=")).append(imageWidth).append(" cap=").append(Math.round((float)imageWidth * 0.22F));

         for(XiamenStripPainter.Interchange s : swaps) {
            sb.append(" | idx=").append(s.stationIndex).append(" number=[").append(s.number == null ? "null" : s.number).append("] name=[").append(s.name == null ? "null" : s.name).append("] en=[").append(s.en == null ? "null" : s.en).append(']');
         }

         System.out.println(sb);
      }
   }

   private static String shortLineName(String raw) {
      String original = raw == null ? "" : raw.trim();
      String name = XiamenStripPainter.splitBilingual(original)[0].trim();
      if (name.isEmpty()) {
         name = original;
      }

      name = name.replaceAll("(?i)\\s*line\\s*\\d*$", "").trim();
      if (name.endsWith("\u53f7\u7ebf")) {
         name = name.substring(0, name.length() - 2).trim();
      } else if (name.endsWith("\u7ebf")) {
         name = name.substring(0, name.length() - 1).trim();
      }

      return name.isEmpty() ? original : name;
   }

   private static String fitToWidth(Graphics2D g, Font font, String text, int maxWidth) {
      if (text != null && !text.isEmpty() && maxWidth > 4) {
         String cut;
         for(cut = text; cut.length() > 1 && g.getFontMetrics(font).stringWidth(cut + "\u2026") > maxWidth; cut = cut.substring(0, cut.length() - 1)) {
         }

         return cut.length() < text.length() ? cut + "\u2026" : text;
      } else {
         return text == null ? "" : text;
      }
   }

   private static void drawNames(Graphics2D g, int[] xs, String[] cjk, String[] en, int baselineY, int height, int currentIndex, boolean showPassed) {
      float cjkSize = Math.max(7.0F, (float)height * 0.072F);
      float enSize = Math.max(5.0F, (float)height * 0.034F);
      Font cjkFont = XiamenStripPainter.font().deriveFont(1, cjkSize);
      Font enFont = XiamenStripPainter.font().deriveFont(0, enSize);

      for(int i = 0; i < xs.length; ++i) {
         String name = cjk[i] == null ? "" : cjk[i].trim();
         if (!name.isEmpty()) {
            AffineTransform old = g.getTransform();
            g.rotate(Math.toRadians(45.0D), (double)xs[i], (double)baselineY);
            boolean passed = showPassed && i < currentIndex;
            int cjkRgb = i == currentIndex ? 14687003 : (passed ? 7237230 : 1710618);
            int enRgb = i == currentIndex ? 14687003 : (passed ? 11579568 : 7237230);
            g.setFont(cjkFont);
            g.setColor(new Color(cjkRgb));
            int nameW = g.getFontMetrics().stringWidth(name);
            g.drawString(name, xs[i] - nameW, baselineY);
            String enText = en[i] == null ? "" : en[i].trim();
            if (!enText.isEmpty()) {
               g.setFont(enFont);
               g.setColor(new Color(enRgb));
               int enW = g.getFontMetrics().stringWidth(enText);
               g.drawString(enText, xs[i] - enW, baselineY + Math.round(cjkSize * 0.7F));
            }

            g.setTransform(old);
         }
      }

   }

   private static void drawChevron(Graphics2D g, Color color, float baseX, int tipX, int lineY, float thickness, float span, boolean rightward) {
      ChevronArrow.paint(g, color, baseX, (float)tipX, (float)lineY, thickness, span, rightward);
   }

   private static int minIndex(int[] values) {
      int best = 0;

      for(int i = 1; i < values.length; ++i) {
         if (values[i] < values[best]) {
            best = i;
         }
      }

      return best;
   }

   private static int maxIndex(int[] values) {
      int best = 0;

      for(int i = 1; i < values.length; ++i) {
         if (values[i] > values[best]) {
            best = i;
         }
      }

      return best;
   }

   public static void main(String[] args) throws Exception {
      File dir = new File(args.length > 0 ? args[0] : ".");
      dir.mkdirs();
      String[] cjk = new String[]{"\u540e\u6d77", "\u79d1\u82d1", "\u7ea2\u6811\u6e7e\u5357", "\u6df1\u5733\u6e7e\u516c\u56ed", "\u4fa8\u57ce\u4e1c", "\u7af9\u5b50\u6797", "\u8f66\u516c\u5e99", "\u9999\u871c\u6e56"};
      String[] en = new String[]{"Houhai", "Keyuan", "Hongshuwan South", "Shenzhen Bay Park", "Qiaocheng East", "Zhuzilin", "Chegongmiao", "Xiangmihu"};
      XiamenStripPainter.Interchange[] swaps = new XiamenStripPainter.Interchange[]{new XiamenStripPainter.Interchange(0, 8081059, "2", "2\u53f7\u7ebf"), new XiamenStripPainter.Interchange(0, 9317170, "11", "11\u53f7\u7ebf"), new XiamenStripPainter.Interchange(5, 3050327, "1", "1\u53f7\u7ebf"), new XiamenStripPainter.Interchange(5, 3108786, "7", "7\u53f7\u7ebf"), new XiamenStripPainter.Interchange(5, 9317170, "9", "9\u53f7\u7ebf"), new XiamenStripPainter.Interchange(5, 9317170, "11", "11\u53f7\u7ebf")};
      BufferedImage map = paint(cjk, en, 5, 894538, swaps, 0, 5.2F);
      ImageIO.write(map, "png", new File(dir, "sz-route-map.png"));

      for(int d = 0; d <= 3; ++d) {
         BufferedImage variant = paint(cjk, en, 5, 894538, swaps, d, 5.2F);
         ImageIO.write(variant, "png", new File(dir, "sz-route-map-d" + d + ".png"));
      }

      XiamenStripPainter.Interchange[] noNumber = new XiamenStripPainter.Interchange[]{new XiamenStripPainter.Interchange(2, 42321, "", "\u5355\u8f68\u7ebf", "Monorail"), new XiamenStripPainter.Interchange(5, 9317170, "11", "11\u53f7\u7ebf"), new XiamenStripPainter.Interchange(5, 42321, "", "\u5355\u8f68\u7ebf", "Monorail"), new XiamenStripPainter.Interchange(6, 3108786, "", "\u673a\u573a\u7ebf", "")};
      BufferedImage noNumMap = paint(cjk, en, 5, 894538, noNumber, 2, 5.2F);
      ImageIO.write(noNumMap, "png", new File(dir, "sz-route-map-nonumber.png"));
      XiamenStripPainter.Interchange[] realRaw = new XiamenStripPainter.Interchange[]{XiamenStripPainter.Interchange.ofLine(2, 42321, "", "\u5355\u8f68\u7ebf monorail line"), XiamenStripPainter.Interchange.ofLine(5, 9317170, "11", "11\u53f7\u7ebf||Line 11"), XiamenStripPainter.Interchange.ofLine(5, 42321, "", "\u5355\u8f68\u7ebf monorail line"), XiamenStripPainter.Interchange.ofLine(6, 3108786, "", "\u673a\u573a\u7ebf Airport Line")};
      BufferedImage realMap = paint(cjk, en, 5, 894538, realRaw, 2, 5.2F);
      ImageIO.write(realMap, "png", new File(dir, "sz-route-map-nonumber-real.png"));

      for(XiamenStripPainter.Interchange s : realRaw) {
         System.out.println("[preview] raw->number=[" + s.number + "] name=[" + s.name + "] en=[" + s.en + "]");
      }

      BufferedImage panel = ShenzhenDirectionPanel.paint("\u8001\u8857", "Laojie", "\u56fd\u8d38", "Guomao", "\u5927\u5267\u9662", "Grand Theater", 894538, 0, 4.6F);
      ImageIO.write(panel, "png", new File(dir, "sz-door-panel.png"));
      System.out.println("wrote previews to " + dir.getAbsolutePath());
   }
}
