// 深圳地铁版「门上方」面板：本站站名居中，上一站（灰）/ 下一站（黑），下方一条线路带。
package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/** 纯 AWT 绘制（不引用任何 MC / MTR 类型，可离线预览）。 */
public final class ShenzhenDirectionPanel {

    /** 与 {@link XiamenDirectionPanel} 同一档高度，最终由 MTR 拉伸到面板面。 */
    public static final int IMG_HEIGHT = 256;

    public static final int MAX_WIDTH = 8192;

    private static final float PAD_RATIO = 0.055f;

    private ShenzhenDirectionPanel() {
    }

    // 颜色常量（ARGB 里的 RGB 部分）
    private static final int TEXT_DARK = 0x1A1A1A;
    private static final int TEXT_GRAY = 0x8A8A8A;
    private static final int LINE_GRAY = 0xB0B0B0;
    private static final int DOT_RED = 0xE01B1B;

    /**
     * 画门上方那块面板。
     *
     * @param curCjk  本站中文
     * @param curEn   本站英文
     * @param prevCjk 上一站中文（灰）
     * @param prevEn  上一站英文（灰）
     * @param nextCjk 下一站中文（黑）
     * @param nextEn  下一站英文（黑）
     * @param lineRgb 线路色（0xRRGGBB）
     * @param direction MTR 的 {@code ARROW_DIRECTION} 原值：0 = 不画箭头；1 = 箭头在左（整块镜像，
     *                  上一站/下一站对调）；2 = 箭头在右（原版式）；3 = 两端各一个箭头
     */
    public static BufferedImage paint(final String curCjk, final String curEn,
                                      final String prevCjk, final String prevEn,
                                      final String nextCjk, final String nextEn,
                                      final int lineRgb, final int direction, final float aspectRatio) {
        if (!(aspectRatio > 0.05f)) {
            return null;
        }
        int height = IMG_HEIGHT;
        int width = Math.max(height, Math.round(height * aspectRatio));
        if (width > MAX_WIDTH) {
            height = Math.max(48, Math.round(height * (float) MAX_WIDTH / width));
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

            final int lineY = Math.round(height * 0.72f);
            final int stroke = Math.max(2, Math.round(height * 0.028f));
            final int leftX = Math.round(width * 0.115f);
            final int rightX = Math.round(width * 0.885f);
            final int midX = width / 2;
            final int radius = Math.max(3, Math.round(height * 0.038f));

            // 方向档位（MTR 的 ARROW_DIRECTION 原值 0..3）
            final int dir = direction & 0x3;
            final boolean arrowLeft = dir == 1 || dir == 3;
            final boolean arrowRight = dir == 2 || dir == 3;
            // 1（向左）时整块布局镜像：上一站/下一站对调，箭头换到左边朝左
            final boolean mirrored = dir == 1;

            final Color lineColor = new Color((lineRgb >> 16) & 0xFF, (lineRgb >> 8) & 0xFF,
                    lineRgb & 0xFF);
            final int arrowHalf = Math.max(6, Math.round(height * 0.058f));
            // 箭尖与端点圆的<b>间隙</b>（0.03×面板高）：箭尖不顶圆、不压线；
            // 线路带只画到箭头<b>根部</b>（V 的开口那一侧），所以线不会穿过 V 里。
            final int arrowClear = Math.max(2, Math.round(height * 0.030f));
            final int rightTip = rightX - radius - arrowClear;
            final int leftTip = leftX + radius + arrowClear;
            // 箭根 = 箭尖往圆的反方向退 arrowHalf；线路带停在箭根。
            final int lineLeft = arrowLeft ? leftTip + arrowHalf : leftX + radius;
            final int lineRight = arrowRight ? rightTip - arrowHalf : rightX - radius;

            // 线路带：行进方向前方 = 线路色，已过区间 = 灰（mirrored 时左右互换）
            g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.setColor(new Color(mirrored ? lineRgb : LINE_GRAY));
            g.drawLine(lineLeft, lineY, midX, lineY);
            g.setColor(new Color(mirrored ? LINE_GRAY : lineRgb));
            g.drawLine(midX, lineY, lineRight, lineY);

            // 箭头（线路色，粗 V 形）：0 不画 / 1 左端朝左 / 2 右端朝右 / 3 两端
            final int bar = Math.max(4, Math.round(height * 0.030f));
            g.setColor(lineColor);
            g.setStroke(new BasicStroke(bar, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            if (arrowLeft) {
                final java.awt.geom.Path2D.Float leftPath = new java.awt.geom.Path2D.Float();
                leftPath.moveTo(leftTip + arrowHalf, lineY - arrowHalf);
                leftPath.lineTo(leftTip, lineY);
                leftPath.lineTo(leftTip + arrowHalf, lineY + arrowHalf);
                g.draw(leftPath);
            }
            if (arrowRight) {
                final java.awt.geom.Path2D.Float arrowPath = new java.awt.geom.Path2D.Float();
                arrowPath.moveTo(rightTip - arrowHalf, lineY - arrowHalf);
                arrowPath.lineTo(rightTip, lineY);
                arrowPath.lineTo(rightTip - arrowHalf, lineY + arrowHalf);
                g.draw(arrowPath);
            }

            // 站点圆：两端空心，本站实心红；<b>下一站 = 线路色</b>（行进方向那一侧），上一站 = 灰
            g.setStroke(new BasicStroke(Math.max(2, stroke / 2f)));
            final int nextCircleX = mirrored ? leftX : rightX;
            final int prevCircleX = mirrored ? rightX : leftX;
            g.setColor(new Color(LINE_GRAY));
            g.drawOval(prevCircleX - radius, lineY - radius, radius * 2, radius * 2);
            g.setColor(lineColor);
            g.drawOval(nextCircleX - radius, lineY - radius, radius * 2, radius * 2);
            g.setColor(new Color(DOT_RED));
            g.fillOval(midX - radius, lineY - radius, radius * 2, radius * 2);

            final Font base = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
            final Font basePlain = XiamenStripPainter.font().deriveFont(Font.PLAIN, 100f);

            // 本站：中文居中、英文在下面
            drawFit(g, curCjk, base, height * 0.34f, width * 0.42f,
                    width * 0.29f, height * 0.17f, height * 0.47f, TEXT_DARK, true);
            drawFit(g, curEn, basePlain, height * 0.13f, width * 0.36f,
                    width * 0.32f, height * 0.47f, height * 0.57f, TEXT_DARK, true);

            // 上一站（灰）/ 下一站（黑）：mirrored（方向 1）时左右对调 —— 右圈变上一站、左圈变下一站
            final String leftCjk = mirrored ? nextCjk : prevCjk;
            final String leftEn = mirrored ? nextEn : prevEn;
            final int leftRgb = mirrored ? TEXT_DARK : TEXT_GRAY;
            final String rightCjk = mirrored ? prevCjk : nextCjk;
            final String rightEn = mirrored ? prevEn : nextEn;
            final int rightRgb = mirrored ? TEXT_GRAY : TEXT_DARK;

            // 文字框以圆圈中心为准左右居中
            drawFit(g, leftCjk, base, height * 0.16f, width * 0.26f,
                    leftX - width * 0.13f + width * 0.035f, height * 0.42f, height * 0.52f, leftRgb, true);
            drawFit(g, leftEn, basePlain, height * 0.085f, width * 0.24f,
                    leftX - width * 0.12f + width * 0.035f, height * 0.52f, height * 0.59f, leftRgb, true);
            drawFit(g, rightCjk, base, height * 0.175f, width * 0.26f,
                    rightX - width * 0.13f - width * 0.035f, height * 0.40f, height * 0.51f, rightRgb, true);
            drawFit(g, rightEn, basePlain, height * 0.09f, width * 0.24f,
                    rightX - width * 0.12f - width * 0.035f, height * 0.51f, height * 0.58f, rightRgb, true);

            // 圆下方的「上一站 / 下一站」（跟着镜像一起换边）
            drawFit(g, mirrored ? "下一站" : "上一站", base, height * 0.075f, width * 0.16f,
                    leftX - width * 0.08f, height * 0.80f, height * 0.875f, leftRgb, true);
            drawFit(g, mirrored ? "Next Station" : "Previous Station", basePlain, height * 0.052f,
                    width * 0.20f, leftX - width * 0.10f, height * 0.875f, height * 0.94f, leftRgb, true);
            drawFit(g, mirrored ? "上一站" : "下一站", base, height * 0.075f, width * 0.16f,
                    rightX - width * 0.08f, height * 0.80f, height * 0.875f, rightRgb, true);
            drawFit(g, mirrored ? "Previous Station" : "Next Station", basePlain, height * 0.052f,
                    width * 0.20f, rightX - width * 0.10f, height * 0.875f, height * 0.94f, rightRgb, true);

        } finally {
            g.dispose();
        }
        return image;
    }

    /** 一行字塞进给定矩形：字号从 max 往下收，直到宽高都放得下。 */
    private static void drawFit(final Graphics2D g, final String text, final Font base,
                                final float maxSize, final float boxWidth,
                                final float boxLeft, final float boxTop, final float boxBottom,
                                final int rgb, final boolean centered) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        float size = Math.max(5f, maxSize);
        int textWidth = g.getFontMetrics(base.deriveFont(size)).stringWidth(text);
        if (textWidth > 0 && textWidth > boxWidth) {
            size = Math.max(5f, size * boxWidth / textWidth);
        }
        final FontMetrics fm = g.getFontMetrics(base.deriveFont(size));
        final float boxHeight = boxBottom - boxTop;
        if (fm.getHeight() > boxHeight) {
            size = Math.max(5f, size * boxHeight / fm.getHeight());
        }
        final Font font = base.deriveFont(size);
        final FontMetrics fit = g.getFontMetrics(font);
        final int w = fit.stringWidth(text);
        final int x = Math.round(centered ? boxLeft + (boxWidth - w) / 2f : boxLeft);
        final int y = Math.round(boxTop + (boxHeight + fit.getAscent() - fit.getDescent()) / 2f);
        g.setFont(font);
        g.setColor(new Color(rgb));
        g.drawString(text, x, y);
    }
}
