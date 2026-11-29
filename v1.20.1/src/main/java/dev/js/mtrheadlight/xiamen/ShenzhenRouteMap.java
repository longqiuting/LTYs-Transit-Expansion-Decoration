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
            g.setStroke(new BasicStroke(thick, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.setColor(lineColor);
            g.drawLine(xs[minIndex(xs)], bandY, xs[maxIndex(xs)], bandY);

            // ---- 两端终点箭头（chevron，指向前进方向）
            final int arrowLen = Math.max(8, Math.round(height * 0.075f));
            final int arrowHalf = Math.max(6, Math.round(height * 0.048f));
            drawChevron(g, lineColor,
                    leftward ? xs[0] - radius - arrowLen - 3 : xs[n - 1] + radius + arrowLen + 3,
                    bandY, arrowLen, arrowHalf, !leftward);

            // ---- 站点圆
            for (int i = 0; i < n; i++) {
                final int cx = xs[i];
                if (i == current) {
                    g.setColor(new Color(DOT_RED));
                    g.fillOval(cx - Math.round(radius * 0.8f), bandY - Math.round(radius * 0.8f),
                            Math.round(radius * 1.6f), Math.round(radius * 1.6f));
                } else {
                    g.setColor(Color.WHITE);
                    g.fillOval(cx - radius, bandY - radius, radius * 2, radius * 2);
                    g.setColor(lineColor);
                    g.setStroke(new BasicStroke(Math.max(2f, thick * 0.55f)));
                    g.drawOval(cx - radius, bandY - radius, radius * 2, radius * 2);
                }
            }

            // ---- 换乘标：圆角矩形（换乘线路色）+ 悬浮线路号 + 号线/英文两行
            if (interchanges != null) {
                for (final XiamenStripPainter.Interchange swap : interchanges) {
                    if (swap == null || swap.stationIndex < 0 || swap.stationIndex >= n) {
                        continue;
                    }
                    drawInterchange(g, xs[swap.stationIndex], bandY, radius, swap, height, leftward);
                }
            }

            // ---- 站名：45° 斜排、圆形上方
            drawNames(g, xs, cjk, en, bandY - radius - Math.round(height * 0.055f), height, leftward);
        } finally {
            g.dispose();
        }
        return image;
    }

    private static void drawInterchange(final Graphics2D g, final int cx, final int bandY,
                                        final int radius, final XiamenStripPainter.Interchange swap,
                                        final int height, final boolean leftward) {
        final int boxH = Math.max(10, Math.round(height * 0.085f));
        final int boxW = Math.max(10, Math.round(boxH * 1.0f));
        final int plateX = cx - boxW / 2;
        final int plateY = bandY + radius + Math.round(height * 0.035f);

        // 尖角箭头：从站点圆下沿指到小牌上沿（线路色）
        final int tipY = plateY - 1;
        final int baseY = bandY + radius;
        final int halfW = Math.max(3, boxH / 4);
        final Color color = new Color((swap.rgb >> 16) & 0xFF, (swap.rgb >> 8) & 0xFF, swap.rgb & 0xFF);
        g.setColor(color);
        g.fillPolygon(new int[] {cx, cx - halfW, cx, cx + halfW},
                new int[] {tipY, baseY, baseY + Math.round(height * 0.008f), baseY}, 4);

        // 底板
        g.setColor(color);
        g.fill(new RoundRectangle2D.Float(plateX, plateY, boxW, boxH, boxH * 0.30f, boxH * 0.30f));

        // 线路号（白色、悬浮在整个标前面）
        final String number = swap.number == null ? "" : swap.number.trim();
        if (!number.isEmpty()) {
            final Font numFont = XiamenStripPainter.font().deriveFont(Font.BOLD, boxH * 0.72f);
            final FontMetrics fm = g.getFontMetrics(numFont);
            final int tw = fm.stringWidth(number);
            g.setFont(numFont);
            g.setColor(Color.WHITE);
            g.drawString(number, plateX + (boxW - tw) / 2f,
                    plateY + (boxH + fm.getAscent() - fm.getDescent()) / 2f);
        }

        // 右侧：「号线」 + 英文（两行，与小牌同高）
        final String tail = "\u53f7\u7ebf";
        final String enName = swap.name == null ? "" : swap.name;
        final Font cjkFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, boxH * 0.42f);
        final Font enFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, boxH * 0.34f);
        final FontMetrics cjkFm = g.getFontMetrics(cjkFont);
        final FontMetrics enFm = g.getFontMetrics(enFont);
        final int textX = plateX + boxW + Math.round(boxH * 0.18f);
        g.setColor(new Color(TEXT_DARK));
        g.setFont(cjkFont);
        g.drawString(tail, textX, plateY + cjkFm.getAscent());
        g.setFont(enFont);
        g.setColor(new Color(TEXT_GRAY));
        g.drawString(enName, textX, plateY + cjkFm.getHeight() + enFm.getAscent() - 1);
    }

    private static void drawNames(final Graphics2D g, final int[] xs, final String[] cjk,
                                  final String[] en, final int baselineY, final int height,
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
            g.rotate(Math.toRadians(-45), xs[i], baselineY);
            g.setFont(cjkFont);
            g.setColor(new Color(TEXT_DARK));
            g.drawString(name, xs[i], baselineY);
            final String enText = en[i] == null ? "" : en[i].trim();
            if (!enText.isEmpty()) {
                g.setFont(enFont);
                g.setColor(new Color(TEXT_GRAY));
                g.drawString(enText, xs[i], baselineY - Math.round(cjkSize * 1.05f));
            }
            g.setTransform(old);
        }
        // leftward 只是镜像站位，斜排文字方向保持可读（实拍也是同一方向）
        if (leftward) {
            g.setColor(new Color(TEXT_GRAY));
        }
    }

    private static void drawChevron(final Graphics2D g, final Color color, final int tipX,
                                    final int lineY, final int len, final int half,
                                    final boolean rightward) {
        final int dir = rightward ? 1 : -1;
        final int back = tipX - dir * len;
        final int notch = tipX - dir * Math.round(len * 0.72f);
        g.setColor(color);
        g.fillPolygon(new int[] {tipX, back, notch, back},
                new int[] {lineY, lineY - half, lineY, lineY + half}, 4);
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

    /** 离线预览：{@code java -cp build/classes/java/main dev.js.mtrheadlight.xiamen.ShenzhenRouteMap out.png} */
    public static void main(final String[] args) throws Exception {
        final String[] cjk = {"第一码头", "滨港科创园", "蝴蝶", "湖滨中路", "将军祠", "文灶", "莲坂"};
        final String[] en = {"First Wharf", "Bingang Technology Park", "Butterfly", "Hubin Middle",
                "Jiangjunci", "Wenzao", "Lianban"};
        final XiamenStripPainter.Interchange[] swaps = new XiamenStripPainter.Interchange[] {
                new XiamenStripPainter.Interchange(1, 0x8A2BE2, "5", "5号线"),
                new XiamenStripPainter.Interchange(3, 0xB22222, "11", "11号线"),
        };
        final BufferedImage image = paint(cjk, en, 2, 0xD8641E, swaps, 0, 6.5f);
        final String out = args.length > 0 ? args[0] : "shenzhen-route-map-preview.png";
        javax.imageio.ImageIO.write(image, "png", new java.io.File(out));
        System.out.println("wrote " + out + " " + image.getWidth() + "x" + image.getHeight());
    }
}
