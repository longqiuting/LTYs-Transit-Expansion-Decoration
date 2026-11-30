// 深圳地铁版屏蔽门线路图（纯 AWT，不引用 MC / MTR 类型，可离线预览）。
package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/**
 * 深圳地铁吊板 / 屏蔽门上的线路图：线路色横带 + 站点圆 + 45° 斜排中英站名 +
 * 换乘站「尖角箭头引出 → 线路色圆角矩形 + 悬浮线路号 + 号线/英文两行」+ 两端终点箭头。
 *
 * <p>和厦门那套（{@link XiamenStripPainter}）是<b>两套独立实现</b>：厦门的换乘标是一排小标签，
 * 深圳是圆角矩形 + 大号数字，版式不同，所以不共用绘制代码。
 */
public final class ShenzhenRouteMap {

    public static final int IMG_HEIGHT = 320;
    public static final int MAX_WIDTH = 8192;

    private static final int TEXT_DARK = 0x1A1A1A;
    private static final int TEXT_GRAY = 0x6E6E6E;
    private static final int PASSED_GRAY = 0xB0B0B0;
    private static final int DOT_RED = 0xE01B1B;

    private ShenzhenRouteMap() {
    }

    /**
     * @param cjk        站名（中文）
     * @param en         站名（英文）
     * @param current    当前站下标
     * @param lineRgb    线路色
     * @param interchanges 换乘站（可为 null）
     * @param direction  0 = 向右，其它 = 向左（与 MTR 的 arrowDirection 一致）
     */
    public static BufferedImage paint(final String[] cjk, final String[] en, final int current,
                                      final int lineRgb, final XiamenStripPainter.Interchange[] interchanges,
                                      final int direction, final float aspectRatio) {
        if (cjk == null || cjk.length < 2 || !(aspectRatio > 0.05f)) {
            return null;
        }
        int height = IMG_HEIGHT;
        int width = Math.max(height, Math.round(height * aspectRatio));
        if (width > MAX_WIDTH) {
            height = Math.max(64, Math.round(height * (float) MAX_WIDTH / width));
            width = MAX_WIDTH;
        }

        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);

            final int n = cjk.length;
            final int pad = Math.max(6, Math.round(width * 0.045f));
            final int bandY = Math.round(height * 0.60f);
            final int thick = Math.max(3, Math.round(height * 0.042f));
            final int radius = Math.max(4, Math.round(height * 0.046f));
            final Color lineColor = new Color((lineRgb >> 16) & 0xFF, (lineRgb >> 8) & 0xFF,
                    lineRgb & 0xFF);
            final boolean leftward = direction != 0;

            final int fromX = pad + radius;
            final int toX = width - pad - radius;
            final float step = (float) (toX - fromX) / (float) (n - 1);
            // 数据顺序从左到右；行进方向向左时整体镜像（站名跟着翻）
            final int[] xs = new int[n];
            for (int i = 0; i < n; i++) {
                final int logical = leftward ? (n - 1 - i) : i;
                xs[logical] = Math.round(fromX + step * i);
            }

            // ---- 线路带
            final int arrowLen = Math.max(10, Math.round(thick * 2.6f));
            final int arrowHalf = Math.max(7, Math.round(thick * 1.7f));
            final int endCx = xs[n - 1];
            final int tipX = leftward ? endCx + radius + 2 : endCx - radius - 2;
            final int shaftEnd = leftward ? tipX + 1 : tipX - 1;

            g.setStroke(new BasicStroke(thick, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.setColor(lineColor);
            // 已过区间画灰，未走的区间画线路色
            final int curX = xs[current];
            if (leftward) {
                g.setColor(new Color(PASSED_GRAY));
                g.drawLine(curX, bandY, xs[maxIndex(xs)], bandY);
                g.setColor(lineColor);
                g.drawLine(shaftEnd, bandY, curX, bandY);
            } else if (true) {
                g.setColor(new Color(PASSED_GRAY));
                g.drawLine(xs[minIndex(xs)], bandY, curX, bandY);
                g.setColor(lineColor);
                g.drawLine(curX, bandY, shaftEnd, bandY);
            }

            // ---- 终点箭头：夹在线路带与终点圆之间，箭尖顶着圆
            drawChevron(g, lineColor, tipX, bandY, arrowLen, arrowHalf, !leftward);

            // ---- 站点圆
            for (int i = 0; i < n; i++) {
                final int cx = xs[i];
                g.setColor(Color.WHITE);
                g.fillOval(cx - radius, bandY - radius, radius * 2, radius * 2);
                if (i == current) {
                    final int dot = Math.round(radius * 0.62f);
                    g.setColor(new Color(DOT_RED));
                    g.fillOval(cx - dot, bandY - dot, dot * 2, dot * 2);
                }
                final boolean ringPassed = i < current;
                g.setColor(ringPassed ? new Color(PASSED_GRAY) : lineColor);
                g.setStroke(new BasicStroke(Math.max(2f, thick * 0.55f)));
                g.drawOval(cx - radius, bandY - radius, radius * 2, radius * 2);
            }

            // ---- 换乘标：圆角矩形（换乘线路色）+ 悬浮线路号 + 号线/英文两行
            if (interchanges != null) {
                final java.util.Map<Integer, java.util.List<XiamenStripPainter.Interchange>> byStation =
                        new java.util.TreeMap<>();
                for (final XiamenStripPainter.Interchange swap : interchanges) {
                    if (swap == null || swap.stationIndex < 0 || swap.stationIndex >= n) {
                        continue;
                    }
                    byStation.computeIfAbsent(Integer.valueOf(swap.stationIndex),
                            k -> new java.util.ArrayList<>()).add(swap);
                }
                for (final java.util.Map.Entry<Integer, java.util.List<XiamenStripPainter.Interchange>> entry
                        : byStation.entrySet()) {
                    final int idx = entry.getKey().intValue();
                    final boolean swapPassed = idx < current;
                    drawInterchangeRow(g, xs[idx], bandY, radius,
                            entry.getValue(), height, swapPassed ? new Color(PASSED_GRAY) : lineColor,
                            swapPassed);
                }
            }

            // ---- 站名：45° 斜排、圆形上方
            drawNames(g, xs, cjk, en, bandY - radius - Math.round(height * 0.12f), height, current, leftward);
        } finally {
            g.dispose();
        }
        return image;
    }

    /** 一个换乘站：站圆下垂一条引线，下面把该站全部换乘线路的标横向排开。 */
    private static void drawInterchangeRow(final Graphics2D g, final int cx, final int bandY,
                                           final int radius,
                                           final java.util.List<XiamenStripPainter.Interchange> swaps,
                                           final int height, final Color lineColor, final boolean passed) {
        // 标的高度按可用空间自适应（多线换乘要能竖着排完）
        final int count = swaps.size();
        final int plateY = bandY + radius + Math.round(height * 0.075f);
        final int avail = Math.max(10, height - plateY - Math.max(2, Math.round(height * 0.02f)));
        int boxH = Math.max(9, Math.round(height * 0.082f));
        int gapV = Math.round(boxH * 0.26f);
        while (count > 0 && count * boxH + (count - 1) * gapV > avail && boxH > 8) {
            boxH--;
            gapV = Math.round(boxH * 0.26f);
        }

        // 引线：用「当前线路色」（实拍就是这样，不是换乘线路色）
        final Color pinColor = lineColor;
        final int tipY = plateY - 1;
        final int baseY = bandY + radius - 1;
        final int halfW = Math.max(3, Math.round(radius * 0.55f));
        final int taperY = tipY - Math.round((tipY - baseY) * 0.38f);
        g.setColor(pinColor);
        g.fillRect(cx - halfW, baseY, halfW * 2, taperY - baseY);
        g.fillPolygon(new int[] {cx, cx - halfW, cx + halfW}, new int[] {tipY, taperY, taperY}, 3);

        // 标：宽高按内容算，整排以站心居中
        final String tail = "号线";
        final Font numFont = XiamenStripPainter.font().deriveFont(Font.BOLD, boxH * 0.74f);
        final Font tailFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, boxH * 0.34f);
        final FontMetrics numFm = g.getFontMetrics(numFont);
        final FontMetrics tailFm = g.getFontMetrics(tailFont);
        final int gap = Math.max(1, Math.round(boxH * 0.10f));
        final int padX = Math.max(2, Math.round(boxH * 0.22f));

        // 竖着排：每条换乘线路一个标，自上而下堆叠，全部以站心中线对齐
        for (int i = 0; i < swaps.size(); i++) {
            final String number = swaps.get(i).number == null ? "" : swaps.get(i).number.trim();
            final int numW = number.isEmpty() ? 0 : numFm.stringWidth(number);
            final Font tailEnFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, boxH * 0.26f);
            final int tailEnW = number.isEmpty() ? 0
                    : g.getFontMetrics(tailEnFont).stringWidth("Line " + number);
            final int boxW = Math.max(boxH,
                    numW + gap + Math.max(tailFm.stringWidth(tail), tailEnW) + padX * 2);
            final int y = plateY + i * (boxH + gapV);
            drawBadge(g, cx - boxW / 2, y, boxH, boxW, swaps.get(i), numFont, tailFont, numFm,
                    tailFm, padX, gap, tail, passed);
        }
    }

    private static void drawBadge(final Graphics2D g, final int x, final int y, final int boxH,
                                  final int boxW, final XiamenStripPainter.Interchange swap,
                                  final Font numFont, final Font tailFont, final FontMetrics numFm,
                                  final FontMetrics tailFm, final int padX, final int gap,
                                  final String tail, final boolean passed) {
        final int rgb = passed ? PASSED_GRAY : swap.rgb;
        g.setColor(new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF));
        g.fill(new RoundRectangle2D.Float(x, y, boxW, boxH, boxH * 0.16f, boxH * 0.16f));

        final String number = swap.number == null ? "" : swap.number.trim();
        int textX = x + padX;
        g.setColor(Color.WHITE);
        if (!number.isEmpty()) {
            g.setFont(numFont);
            g.drawString(number, textX, y + (boxH + numFm.getAscent() - numFm.getDescent()) / 2);
            textX += numFm.stringWidth(number) + gap;
        }
        // 右边两行：「号线」在上、英文在下（都在标里，和数字同高）
        final Font tailEnFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, boxH * 0.26f);
        g.setFont(tailFont);
        g.drawString(tail, textX, y + boxH * 0.14f + tailFm.getAscent() * 0.5f + tailFm.getHeight() * 0.35f);
        final String en = number.isEmpty() ? "" : "Line " + number;
        if (!en.isEmpty()) {
            g.setFont(tailEnFont);
            g.drawString(en, textX, y + boxH * 0.84f);
        }
    }

    private static void drawNames(final Graphics2D g, final int[] xs, final String[] cjk,
                                  final String[] en, final int baselineY, final int height, final int currentIndex,
                                  final boolean leftward) {
        final float cjkSize = Math.max(7f, height * 0.072f);
        final float enSize = Math.max(5f, height * 0.034f);
        final Font cjkFont = XiamenStripPainter.font().deriveFont(Font.BOLD, cjkSize);
        final Font enFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, enSize);
        for (int i = 0; i < xs.length; i++) {
            final String name = cjk[i] == null ? "" : cjk[i].trim();
            if (name.isEmpty()) {
                continue;
            }
            final AffineTransform old = g.getTransform();
            g.rotate(Math.toRadians(45), xs[i], baselineY);
            // 行进方向已经过的站整站变灰；当前站（中英）变红
            final boolean passed = i < currentIndex;
            final int cjkRgb = i == currentIndex ? DOT_RED : (passed ? TEXT_GRAY : TEXT_DARK);
            final int enRgb = i == currentIndex ? DOT_RED : (passed ? PASSED_GRAY : TEXT_GRAY);
            g.setFont(cjkFont);
            g.setColor(new Color(cjkRgb));
            final int nameW = g.getFontMetrics().stringWidth(name);
            g.drawString(name, xs[i] - nameW, baselineY);
            final String enText = en[i] == null ? "" : en[i].trim();
            if (!enText.isEmpty()) {
                g.setFont(enFont);
                g.setColor(new Color(enRgb));
                final int enW = g.getFontMetrics().stringWidth(enText);
                g.drawString(enText, xs[i] - enW, baselineY + Math.round(cjkSize * 0.95f));
            }
            g.setTransform(old);
        }
    }

    private static void drawChevron(final Graphics2D g, final Color color, final int tipX,
                                    final int lineY, final int len, final int half,
                                    final boolean rightward) {
        final int dir = rightward ? 1 : -1;
        final int bar = Math.max(3, Math.round(half * 0.42f));
        final java.awt.geom.Path2D.Float path = new java.awt.geom.Path2D.Float();
        path.moveTo(tipX - dir * half, lineY - half);
        path.lineTo(tipX, lineY);
        path.lineTo(tipX - dir * half, lineY + half);
        g.setColor(color);
        g.setStroke(new BasicStroke(bar, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(path);
    }

    private static int minIndex(final int[] values) {
        int best = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i] < values[best]) {
                best = i;
            }
        }
        return best;
    }

    private static int maxIndex(final int[] values) {
        int best = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i] > values[best]) {
                best = i;
            }
        }
        return best;
    }

    /** 离线预览：{@code java -cp build/classes/java/main dev.js.mtrheadlight.xiamen.ShenzhenRouteMap <outDir>} */
    public static void main(final String[] args) throws Exception {
        final java.io.File dir = new java.io.File(args.length > 0 ? args[0] : ".");
        dir.mkdirs();

        final String[] cjk = {"后海", "科苑", "红树湾南", "深圳湾公园", "侨城东", "竹子林", "车公庙", "香蜜湖"};
        final String[] en = {"Houhai", "Keyuan", "Hongshuwan South", "Shenzhen Bay Park",
                "Qiaocheng East", "Zhuzilin", "Chegongmiao", "Xiangmihu"};
        final XiamenStripPainter.Interchange[] swaps = new XiamenStripPainter.Interchange[] {
                new XiamenStripPainter.Interchange(0, 0x7B4EA3, "2", "2号线"),
                new XiamenStripPainter.Interchange(0, 0x8E2B32, "11", "11号线"),
                new XiamenStripPainter.Interchange(5, 0x2E8B57, "1", "1号线"),
                new XiamenStripPainter.Interchange(5, 0x2F6FB2, "7", "7号线"),
                new XiamenStripPainter.Interchange(5, 0x8E2B32, "9", "9号线"),
                new XiamenStripPainter.Interchange(5, 0x8E2B32, "11", "11号线"),
        };
        final BufferedImage map = paint(cjk, en, 5, 0x0DA64A, swaps, 0, 5.2f);
        javax.imageio.ImageIO.write(map, "png", new java.io.File(dir, "sz-route-map.png"));
        final BufferedImage mapL = paint(cjk, en, 5, 0x0DA64A, swaps, 2, 5.2f);
        javax.imageio.ImageIO.write(mapL, "png", new java.io.File(dir, "sz-route-map-left.png"));

        final BufferedImage panel = ShenzhenDirectionPanel.paint("老街", "Laojie",
                "国贸", "Guomao", "大剧院", "Grand Theater", 0x0DA64A, 4.6f);
        javax.imageio.ImageIO.write(panel, "png", new java.io.File(dir, "sz-door-panel.png"));
        System.out.println("wrote previews to " + dir.getAbsolutePath());
    }
}
