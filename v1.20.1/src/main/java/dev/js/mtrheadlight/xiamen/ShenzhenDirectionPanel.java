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

    /** 纹理高度上限；实际高度跟随 MTR 动态纹理分辨率，见 {@link #imgHeight()}。 */
    public static final int IMG_HEIGHT_MAX = 256;

    public static final int MAX_WIDTH = 4096;

    /** 当前纹理高度 = {@code min(256, 2^(MTR 分辨率 + 5))}。 */
    public static int imgHeight() {
        return DynamicTexScale.height(IMG_HEIGHT_MAX);
    }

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
        // 旧签名 = 白底（玻璃 / 离线预览）。
        return paint(curCjk, curEn, prevCjk, prevEn, nextCjk, nextEn, lineRgb, direction, aspectRatio, false);
    }

    /**
     * @param transparent {@code true} = 不铺白底（吊板：透明底）；{@code false} = 整图铺不透明纯白（玻璃）
     */
    public static BufferedImage paint(final String curCjk, final String curEn,
                                      final String prevCjk, final String prevEn,
                                      final String nextCjk, final String nextEn,
                                      final int lineRgb, final int direction, final float aspectRatio,
                                      final boolean transparent) {
        if (!(aspectRatio > 0.05f)) {
            return null;
        }
        int height = imgHeight();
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
            // 吊板用透明画布：不预填任何颜色（尤其不能填黑 —— 抗锯齿会沿边缘发黑边）。
            if (!transparent) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, width, height);
            }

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
            // 箭头：臂粗 = 杆粗 = 线路带宽 stroke（线路带在右端直接拐成 V，接缝是一条直线）；
            // 线路带画到 V 的<b>内凹口</b>，凹口里再压一小段同色填充 —— 带子和箭头之间不留白缝。
            final float arrowT = Math.max(2f, stroke);
            final float arrowSpan = arrowT * 2.0f;
            final int arrowNotch = Math.round(ChevronArrow.notchInset(arrowT));
            // 箭尖直接顶住端点圆（gap = 0，V 的 MITER 尖角正好落在圆环上；实机看就是“箭头戳进圆里”）。
            // 以前留 0.03×面板高，横向拉伸后实机上是一条明显的白缝。
            final int arrowClear = 0;
            final int rightTip = rightX - radius - arrowClear;
            final int leftTip = leftX + radius + arrowClear;
            final int lineLeft = arrowLeft ? leftTip + arrowNotch : leftX + radius;
            final int lineRight = arrowRight ? rightTip - arrowNotch : rightX - radius;

            // 线路带：只有 1（向左）/ 2（向右）才区分已过区间（灰）；
            // 0（无方向）和 3（两端）整条带子都是线路色，不分左右 —— 以前默认「左灰右色」，
            // 结果 0 / 3 左边那半截永远是灰的。
            g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            final int bandLeft = dir == 2 ? LINE_GRAY : lineRgb;
            final int bandRight = dir == 1 ? LINE_GRAY : lineRgb;
            if (bandLeft == bandRight) {
                g.setColor(new Color(lineRgb));
                g.drawLine(lineLeft, lineY, lineRight, lineY);
            } else {
                g.setColor(new Color(bandLeft));
                g.drawLine(lineLeft, lineY, midX, lineY);
                g.setColor(new Color(bandRight));
                g.drawLine(midX, lineY, lineRight, lineY);
            }

            // 箭头（线路色，粗箭杆 + 粗 V）：0 不画 / 1 左端朝左 / 2 右端朝右 / 3 两端
            if (arrowLeft) {
                ChevronArrow.paint(g, lineColor, lineLeft, leftTip, lineY, arrowT, arrowSpan, false);
            }
            if (arrowRight) {
                ChevronArrow.paint(g, lineColor, lineRight, rightTip, lineY, arrowT, arrowSpan, true);
            }

            // 站点圆：两端空心，本站实心红；<b>下一站 = 线路色</b>（行进方向那一侧），上一站 = 灰
            g.setStroke(new BasicStroke(Math.max(2, stroke / 2f)));
            final int nextCircleX = mirrored ? leftX : rightX;
            final int prevCircleX = mirrored ? rightX : leftX;
            // 0（无方向）/ 3（两端）整条带子都是线路色，上一站那个圆圈也跟着线路色；
            // 1 / 2 才区分「已过站」灰。
            g.setColor(dir == 0 || dir == 3 ? lineColor : new Color(LINE_GRAY));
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
