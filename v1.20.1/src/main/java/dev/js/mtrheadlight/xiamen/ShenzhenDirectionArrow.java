// 深圳地铁版「往 XX 方向」段：线路色圆角标（线路号 + 号线）+ 终点站中英双语 + 粗 V 形方向箭头。
// 纯 AWT（不引用 MC / MTR 类型，可离线预览），与 ShenzhenRouteMap / ShenzhenDirectionPanel 是
// 三套独立版式：线路图是站序条带，站名面板是本站/上下站，这一张是“往终点站方向”。
package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/**
 * 「往 &lt;终点站&gt; 方向」面板。
 *
 * <p>版式（右行 / 0 / 2 / 3）：{@code [线路色标 4号线] 往 机场东 方向 / To Airport East  ➔}</p>
 * <p>版式（左行 / 1）：整块左右镜像 —— 箭头在最左、文字居中、线路标在最右。</p>
 *
 * <p>方向档位（MTR {@code ARROW_DIRECTION}）：0 = 不画箭头；1 = 左侧朝左；2 = 右侧朝右；
 * 3 = 两端各一个。</p>
 *
 * @see ShenzhenRouteMap 线路图
 * @see ShenzhenDirectionPanel 门上方站名面板
 */
public final class ShenzhenDirectionArrow {

    public static final int IMG_HEIGHT = 256;

    public static final int MAX_WIDTH = 8192;

    private static final int TEXT_DARK = 0x1A1A1A;

    private static final int TEXT_GRAY = 0x6E6E6E;

    private ShenzhenDirectionArrow() {
    }

    /**
     * 画一张「往 XX 方向」。
     *
     * @param terminalCjk 终点站中文（MTR 的 destination = 线路终点站）
     * @param terminalEn  终点站英文
     * @param lineRgb     线路色 {@code 0xRRGGBB}
     * @param lineNumber  线路号（{@code 4}；空串时只画线路色方块，不写数字）
     * @param direction   MTR 的 {@code ARROW_DIRECTION} 原值：0 = 不画箭头；1 = 左侧朝左（整版镜像）；
     *                    2 = 右侧朝右；3 = 两端各一个
     * @param aspectRatio 面板的 宽/高
     */
    public static BufferedImage paint(final String terminalCjk, final String terminalEn,
                                      final int lineRgb, final String lineNumber,
                                      final int direction, final float aspectRatio) {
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

            final Color lineColor = new Color((lineRgb >> 16) & 0xFF, (lineRgb >> 8) & 0xFF,
                    lineRgb & 0xFF);

            final int dir = direction & 0x3;
            final boolean arrowLeft = dir == 1 || dir == 3;
            final boolean arrowRight = dir == 2 || dir == 3;
            // 1（向左）时整块布局镜像：标在右、文字靠左
            final boolean mirrored = dir == 1;

            final int margin = Math.max(4, Math.round(height * 0.11f));
            final int arrowW = Math.max(8, Math.round(height * 0.28f));
            final int arrowH = Math.max(7, Math.round(height * 0.24f));
            // 箭尖离边缘再留一点（V 形的斜接会往外探出几个像素，否则会被裁掉）。
            final int guard = Math.max(3, Math.round(arrowH * 0.30f));
            final int arrowCy = height / 2;
            if (arrowLeft) {
                drawChevron(g, lineColor, margin + guard + arrowW / 2, arrowCy, arrowW, arrowH, false);
            }
            if (arrowRight) {
                drawChevron(g, lineColor, width - margin - guard - arrowW / 2, arrowCy, arrowW, arrowH, true);
            }

            // 内容区：有箭头的那一侧留出来（两侧都有时两边都留）
            final int arrowZone = arrowW + guard;
            final int contentLeft = arrowLeft ? margin + arrowZone + margin : margin;
            final int contentRight = arrowRight ? width - margin - arrowZone - margin : width - margin;
            int textLeft = contentLeft;

            // ---- 线路色标：圆角矩形 + 大号线路号 + 「号线」
            final String number = lineNumber == null ? "" : lineNumber.trim();
            if (!number.isEmpty()) {
                final int boxH = Math.max(9, Math.round(height * 0.40f));
                final Font numFont = XiamenStripPainter.font().deriveFont(Font.BOLD, boxH * 0.74f);
                final Font tailFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, boxH * 0.34f);
                final FontMetrics numFm = g.getFontMetrics(numFont);
                final FontMetrics tailFm = g.getFontMetrics(tailFont);
                final int gap = Math.max(1, Math.round(boxH * 0.10f));
                final int padX = Math.max(2, Math.round(boxH * 0.22f));
                final String tail = "号线";
                final int boxW = Math.max(boxH,
                        numFm.stringWidth(number) + gap + tailFm.stringWidth(tail) + padX * 2);
                final int boxX = mirrored ? contentRight - boxW : contentLeft;
                final int boxY = (height - boxH) / 2;

                g.setColor(lineColor);
                g.fill(new RoundRectangle2D.Float(boxX, boxY, boxW, boxH,
                        boxH * 0.18f, boxH * 0.18f));
                g.setColor(Color.WHITE);
                g.setFont(numFont);
                g.drawString(number, boxX + padX,
                        boxY + (boxH + numFm.getAscent() - numFm.getDescent()) / 2f);
                g.setFont(tailFont);
                g.drawString(tail, boxX + padX + numFm.stringWidth(number) + gap,
                        boxY + boxH * 0.18f + tailFm.getAscent() * 0.5f + tailFm.getHeight() * 0.30f);

                if (mirrored) {
                    textLeft = contentLeft;
                    final int textRight = boxX - gap * 3;
                    drawTexts(g, terminalCjk, terminalEn, textLeft, textRight, height);
                } else {
                    textLeft = boxX + boxW + gap * 3;
                    drawTexts(g, terminalCjk, terminalEn, textLeft, contentRight, height);
                }
            } else {
                drawTexts(g, terminalCjk, terminalEn, textLeft, contentRight, height);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    /** 「往 XX 方向」+ 英文 {@code To XX}，塞进 [left, right] 这一段。 */
    private static void drawTexts(final Graphics2D g, final String terminalCjk, final String terminalEn,
                                  final int left, final int right, final int height) {
        final int width = Math.max(0, right - left);
        if (width <= 2) {
            return;
        }
        final String cjk = terminalCjk == null ? "" : terminalCjk.trim();
        final String en = terminalEn == null ? "" : terminalEn.trim();
        final String line1 = cjk.isEmpty() ? "往 终点站 方向" : "往" + cjk + "方向";
        final String line2 = en.isEmpty() ? "" : "To " + en;

        final Font base = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
        final Font basePlain = XiamenStripPainter.font().deriveFont(Font.PLAIN, 100f);

        drawFit(g, line1, base, height * 0.30f, width,
                left, height * 0.18f, height * 0.62f, TEXT_DARK, false);
        if (!line2.isEmpty()) {
            drawFit(g, line2, basePlain, height * 0.13f, width,
                    left, height * 0.62f, height * 0.86f, TEXT_GRAY, false);
        }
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

    /** 粗 V 形箭头（{@code rightward = false} 时朝左）。 */
    private static void drawChevron(final Graphics2D g, final Color color, final int cx, final int cy,
                                    final int len, final int half, final boolean rightward) {
        final int dir = rightward ? 1 : -1;
        final int bar = Math.max(4, Math.round(half * 0.55f));
        final Path2D.Float path = new Path2D.Float();
        path.moveTo(cx - dir * len / 2f, cy - half);
        path.lineTo(cx + dir * len / 2f, cy);
        path.lineTo(cx - dir * len / 2f, cy + half);
        g.setColor(color);
        g.setStroke(new BasicStroke(bar, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        g.draw(path);
    }
}
