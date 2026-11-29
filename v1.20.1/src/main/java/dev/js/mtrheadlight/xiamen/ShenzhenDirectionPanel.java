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
     */
    public static BufferedImage paint(final String curCjk, final String curEn,
                                      final String prevCjk, final String prevEn,
                                      final String nextCjk, final String nextEn,
                                      final int lineRgb, final float aspectRatio) {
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
            final int leftX = Math.round(width * 0.08f);
            final int rightX = Math.round(width * 0.92f);
            final int midX = width / 2;
            final int radius = Math.max(3, Math.round(height * 0.038f));

            // 线路带：左灰（已过区间） / 右线路色（行进方向）
            g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            g.setColor(new Color(LINE_GRAY));
            g.drawLine(leftX, lineY, midX, lineY);
            final Color lineColor = new Color((lineRgb >> 16) & 0xFF, (lineRgb >> 8) & 0xFF,
                    lineRgb & 0xFF);
            g.setColor(lineColor);
            g.drawLine(midX, lineY, Math.max(midX, rightX - radius), lineY);

            // 右端箭头（线路色）
            final int ah = Math.max(4, Math.round(height * 0.045f));
            final int ax = Math.max(midX + ah, rightX - radius - Math.round(height * 0.02f));
            g.setColor(lineColor);
            g.fillPolygon(new int[] {ax, ax - ah, ax - ah},
                    new int[] {lineY, lineY - ah / 2, lineY + ah / 2}, 3);

            // 站点圆：两端空心，本站实心红
            g.setStroke(new BasicStroke(Math.max(2, stroke / 2f)));
            g.setColor(new Color(LINE_GRAY));
            g.drawOval(leftX - radius, lineY - radius, radius * 2, radius * 2);
            g.drawOval(rightX - radius, lineY - radius, radius * 2, radius * 2);
            g.setColor(new Color(DOT_RED));
            g.fillOval(midX - radius, lineY - radius, radius * 2, radius * 2);

            final Font base = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
            final Font basePlain = XiamenStripPainter.font().deriveFont(Font.PLAIN, 100f);

            // 本站：中文居中、英文在下面
            drawFit(g, curCjk, base, height * 0.26f, width * 0.34f,
                    width * 0.33f, height * 0.05f, height * 0.30f, TEXT_DARK, true);
            drawFit(g, curEn, basePlain, height * 0.105f, width * 0.34f,
                    width * 0.33f, height * 0.31f, height * 0.40f, TEXT_DARK, true);

            // 上一站（灰，左）/ 下一站（黑，右）
            drawFit(g, prevCjk, base, height * 0.135f, width * 0.22f,
                    width * 0.02f, height * 0.46f, height * 0.55f, TEXT_GRAY, true);
            drawFit(g, prevEn, basePlain, height * 0.075f, width * 0.22f,
                    width * 0.02f, height * 0.55f, height * 0.61f, TEXT_GRAY, true);
            drawFit(g, nextCjk, base, height * 0.155f, width * 0.22f,
                    width * 0.76f, height * 0.44f, height * 0.54f, TEXT_DARK, true);
            drawFit(g, nextEn, basePlain, height * 0.08f, width * 0.22f,
                    width * 0.76f, height * 0.54f, height * 0.60f, TEXT_DARK, true);

            // 圆下方的「上一站 / 下一站」
            drawFit(g, "上一站", base, height * 0.075f, width * 0.16f,
                    width * 0.0f, height * 0.80f, height * 0.875f, TEXT_GRAY, true);
            drawFit(g, "Previous Station", basePlain, height * 0.052f, width * 0.20f,
                    width * 0.0f, height * 0.875f, height * 0.94f, TEXT_GRAY, true);
            drawFit(g, "下一站", base, height * 0.075f, width * 0.16f,
                    width * 0.84f, height * 0.80f, height * 0.875f, TEXT_DARK, true);
            drawFit(g, "Next Station", basePlain, height * 0.052f, width * 0.20f,
                    width * 0.80f, height * 0.875f, height * 0.94f, TEXT_DARK, true);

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
