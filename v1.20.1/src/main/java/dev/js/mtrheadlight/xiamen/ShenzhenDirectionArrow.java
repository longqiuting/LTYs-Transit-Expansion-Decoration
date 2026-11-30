// 深圳地铁版「往 XX 方向」段：中文「往X」+ 英文「To X」+ 线路色大圆角标（线路号 / 号线 / Line N）
// + 黑色粗实心直角箭头。纯 AWT（不引用 MC / MTR 类型，可离线预览），与 ShenzhenRouteMap /
// ShenzhenDirectionPanel 是三套独立版式：线路图是站序条带，站名面板是本站/上下站，
// 这一张是“往终点站方向”。
//
// 版式（按用户给的版式图，比例全部以面板高 h 为基准）：
//   [往沙田]        [ 14 |号线 ]   ➜
//   [To ShaTian]    [    |Line 14]
//    · 中文 0.40h 粗体黑；英文 0.28×中文，居中对齐中文块
//    · 线路色圆角矩形高 0.55h、大圆角；号码 0.62×矩形高，右侧上下两行小字各 0.22~0.24
//    · 箭头：实心直角箭头（不是 V 形 chevron），总高 0.46h（≈ 线路号圆角标 0.55h 的视觉高度）、
//      杆粗 0.13h、长 0.30h、头部长 0.15h，与厦门款共用同一个形状
//    · 全体垂直居中（箭头对准文字块中线）；左边距 ≥0.06h，箭头尖端离右边 0.05h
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
 * 「往 &lt;终点站&gt; 方向」段（深圳款式）。
 *
 * <p>版式（右行 / 0 / 2 / 3）：{@code 往沙田 / To ShaTian   14号线 Line 14  ➜}</p>
 * <p>版式（左行 / 1）：整块左右镜像 —— 箭头在最左朝左，色标紧随其后，文字块在最右。</p>
 *
 * <p>方向档位（MTR {@code ARROW_DIRECTION}）：0 = 不画箭头；1 = 左侧朝左（整版镜像）；
 * 2 = 右侧朝右；3 = 两端各一个。</p>
 *
 * @see ShenzhenRouteMap 线路图
 * @see ShenzhenDirectionPanel 门上方站名面板
 * @see XiamenDirectionArrow 厦门款（下一站 + 方向）
 */
public final class ShenzhenDirectionArrow {

    public static final int IMG_HEIGHT = 256;

    public static final int MAX_WIDTH = 8192;

    private static final int TEXT_DARK = 0x111111;

    private static final int TEXT_GRAY = 0x3A3A3A;

    /** 左边距 / 右边距（箭头尖端离边缘）。 */
    public static final float MARGIN_LEFT = 0.06f;
    public static final float MARGIN_RIGHT = 0.05f;

    /** 中文「往X」字号 ÷ h。 */
    public static final float CJK_RATIO = 0.40f;

    /** 英文「To X」字号 ÷ 中文字号。 */
    public static final float EN_RATIO = 0.28f;

    /** 线路色圆角标高度 ÷ h。 */
    public static final float BADGE_RATIO = 0.55f;

    /** 圆角标里号码字号 ÷ 标高。 */
    public static final float BADGE_NUMBER_RATIO = 0.62f;

    /** 圆角标里「号线 / Line N」字号 ÷ 标高（0.22~0.24）。 */
    public static final float BADGE_SIDE_RATIO = 0.23f;

    /** 箭头总长 ÷ h（粗大直角箭头，远看仍是一支「➜」）。 */
    public static final float ARROW_LEN_RATIO = 0.30f;

    /** 箭头总高（上下三角尖到尖）÷ h —— 与线路号圆角标同高。 */
    public static final float ARROW_HEIGHT_RATIO = 0.46f;

    /** 箭杆粗细 ÷ h（明显粗于文字笔画）。 */
    public static final float ARROW_THICK_RATIO = 0.13f;

    /** 箭头头部水平长度 ÷ h。 */
    public static final float ARROW_HEAD_LEN_RATIO = 0.15f;

    private ShenzhenDirectionArrow() {
    }

    /**
     * 画一张「往 XX 方向」。
     *
     * @param terminalCjk 终点站中文（MTR 的 destination = 线路终点站）
     * @param terminalEn  终点站英文
     * @param lineRgb     线路色 {@code 0xRRGGBB}
     * @param lineNumber  线路号（{@code 14}；空串时不画圆角标，只留文字 + 箭头）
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
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                    RenderingHints.VALUE_STROKE_PURE);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);

            final Color lineColor = new Color((lineRgb >> 16) & 0xFF, (lineRgb >> 8) & 0xFF,
                    lineRgb & 0xFF);

            final int dir = direction & 0x3;
            final boolean arrowLeft = dir == 1 || dir == 3;
            final boolean arrowRight = dir == 2 || dir == 3;
            // 1（向左）时整块布局镜像：箭头在左、色标紧随、文字块在最右。
            final boolean mirrored = dir == 1;

            final float h = height;
            final float ml = h * MARGIN_LEFT;
            final float mr = h * MARGIN_RIGHT;
            final float gapText = h * 0.045f;   // 文字块 → 色标
            final float gapBadge = h * 0.05f;   // 色标 → 箭头
            final float arrowLen = h * ARROW_LEN_RATIO;

            final String number = lineNumber == null ? "" : lineNumber.trim();
            final String cjk = terminalCjk == null ? "" : terminalCjk.trim();
            final String en = terminalEn == null ? "" : terminalEn.trim();
            final String line1 = cjk.isEmpty() ? "往 终点站" : "往" + cjk;
            final String line2 = en.isEmpty() ? "" : "To " + en;

            final Font cjkBase = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
            final Font enBase = XiamenStripPainter.font().deriveFont(Font.PLAIN, 100f);

            // ---- 尺寸：先按版式比例，宽度放不下时整体等比缩（最多迭代 4 次）----
            // 箭头跟着整组走（紧贴色标），只有方向 3 的另一个箭头单独钉在左端。
            final boolean groupArrow = mirrored ? arrowLeft : arrowRight;
            final boolean fixedLeftArrow = arrowLeft && !mirrored;
            final float lead = fixedLeftArrow ? arrowLen + gapBadge : 0f;
            float cjkSize = h * CJK_RATIO;
            float badgeH = h * BADGE_RATIO;
            final float avail = Math.max(16f, width - ml - mr - lead);
            float textW = 0f;
            float badgeW = 0f;
            float groupW = 0f;
            for (int iter = 0; iter < 4; iter++) {
                final Font cjkFont = cjkBase.deriveFont(cjkSize);
                final Font enFont = enBase.deriveFont(cjkSize * EN_RATIO);
                final float cjkW = textWidth(g, cjkFont, line1);
                final float enW = line2.isEmpty() ? 0f : textWidth(g, enFont, line2);
                textW = Math.max(cjkW, enW);
                badgeW = number.isEmpty() ? 0f : badgeWidth(g, badgeH, number);
                groupW = textW
                        + (badgeW > 0f ? gapText + badgeW : 0f)
                        + (groupArrow ? gapBadge + arrowLen : 0f);
                if (groupW <= avail) {
                    break;
                }
                final float k = avail / groupW;
                cjkSize = Math.max(6f, cjkSize * k);
                badgeH = Math.max(8f, badgeH * k);
            }

            final Font cjkFont = cjkBase.deriveFont(cjkSize);
            final Font enFont = enBase.deriveFont(cjkSize * EN_RATIO);
            final FontMetrics cjkFm = g.getFontMetrics(cjkFont);
            final FontMetrics enFm = g.getFontMetrics(enFont);
            textW = Math.max(cjkFm.stringWidth(line1),
                    line2.isEmpty() ? 0 : enFm.stringWidth(line2));

            // 整组在内容区里居中偏左（0.42），最小值同时满足左边距 0.06h。
            final float groupX = ml + lead + Math.max(0f, (avail - groupW) * 0.42f);

            final float cy = h * 0.5f;

            // 文字块两行基线与真实墨迹上下界；箭头按这个中线垂直居中。
            final float totalTextH = cjkFm.getHeight() + enFm.getHeight() * 0.92f;
            final float textTop = cy - totalTextH / 2f;
            final float line1Baseline = textTop + cjkFm.getAscent();
            final float line2Baseline = textTop + cjkFm.getHeight() * 0.92f + enFm.getAscent();
            final float inkBottom = line2.isEmpty()
                    ? line1Baseline + cjkFm.getDescent()
                    : line2Baseline + enFm.getDescent();
            final float textCenterY = (line1Baseline - cjkFm.getAscent() + inkBottom) / 2f;

            // ---- 元素坐标 ----
            float textLeft;
            float textRight;
            float badgeX;
            float arrowX;
            if (mirrored) {
                // [←][色标][文字（右对齐）]
                arrowX = groupX;
                badgeX = groupX + arrowLen + gapBadge;
                textRight = groupX + groupW;
                textLeft = textRight - textW;
            } else {
                // [文字][色标][→]
                textLeft = groupX;
                textRight = textLeft + textW;
                badgeX = badgeW > 0f ? textRight + gapText : textRight;
                arrowX = badgeX + badgeW + (groupArrow ? gapBadge : 0f);
            }

            // ---- 方向箭头（粗大直角箭头，垂直居中于文字块）----
            if (fixedLeftArrow) {
                drawArrow(g, Color.BLACK, ml, textCenterY, h, false);
            }
            if (arrowRight && !mirrored) {
                drawArrow(g, Color.BLACK, arrowX, textCenterY, h, true);
            }
            if (mirrored && arrowLeft) {
                drawArrow(g, Color.BLACK, arrowX, textCenterY, h, false);
            }

            // ---- 文字块：中文一行 + 英文一行（英文居中对齐中文块）----
            final float cjkW = cjkFm.stringWidth(line1);
            final float cjkX = mirrored ? textRight - cjkW : textLeft;
            g.setColor(new Color(TEXT_DARK));
            g.setFont(cjkFont);
            g.drawString(line1, cjkX, line1Baseline);
            if (!line2.isEmpty()) {
                g.setColor(new Color(TEXT_GRAY));
                g.setFont(enFont);
                final float enW = enFm.stringWidth(line2);
                g.drawString(line2, cjkX + (cjkW - enW) / 2f, line2Baseline);
            }

            // ---- 线路色圆角标：号码 + 号线 / Line N ----
            if (badgeW > 0f) {
                drawBadge(g, lineColor, badgeX, cy - badgeH / 2f, badgeH, number);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    /** 线路色圆角标的宽度（大圆角、左右内边距 0.16×标高）。 */
    private static float badgeWidth(final Graphics2D g, final float badgeH, final String number) {
        final Font numFont = XiamenStripPainter.font().deriveFont(Font.BOLD,
                badgeH * BADGE_NUMBER_RATIO);
        final Font sideFont = XiamenStripPainter.font().deriveFont(Font.PLAIN,
                badgeH * BADGE_SIDE_RATIO);
        final float numW = textWidth(g, numFont, number);
        final float sideW = Math.max(textWidth(g, sideFont, "号线"),
                textWidth(g, sideFont, "Line " + number));
        final float pad = badgeH * 0.16f;
        final float inner = badgeH * 0.12f;
        return pad + numW + inner + sideW + pad;
    }

    /** 圆角标：左号码（白色粗体）+ 右侧上下两行小字（号线 / Line N）。 */
    private static void drawBadge(final Graphics2D g, final Color lineColor,
                                  final float x, final float y, final float badgeH,
                                  final String number) {
        final float radius = badgeH * 0.30f;
        g.setColor(lineColor);
        g.fill(new RoundRectangle2D.Float(x, y, badgeWidth(g, badgeH, number), badgeH,
                radius, radius));

        final Font numFont = XiamenStripPainter.font().deriveFont(Font.BOLD,
                badgeH * BADGE_NUMBER_RATIO);
        final Font sideFont = XiamenStripPainter.font().deriveFont(Font.PLAIN,
                badgeH * BADGE_SIDE_RATIO);
        final FontMetrics numFm = g.getFontMetrics(numFont);
        final FontMetrics sideFm = g.getFontMetrics(sideFont);
        final float pad = badgeH * 0.16f;
        final float numW = numFm.stringWidth(number);
        final float sideX = x + pad + numW + badgeH * 0.12f;

        g.setColor(Color.WHITE);
        g.setFont(numFont);
        g.drawString(number, x + pad,
                y + (badgeH + numFm.getAscent() - numFm.getDescent()) / 2f);

        g.setFont(sideFont);
        final float half = badgeH * 0.5f;
        g.drawString("号线", sideX,
                y + half * 0.60f + (sideFm.getAscent() - sideFm.getDescent()) / 2f);
        g.drawString("Line " + number, sideX,
                y + half * 1.40f + (sideFm.getAscent() - sideFm.getDescent()) / 2f);
    }

    private static float textWidth(final Graphics2D g, final Font font, final String text) {
        return text == null || text.isEmpty() ? 0f : g.getFontMetrics(font).stringWidth(text);
    }

    /**
     * 实心直角箭头（{@code rightward = false} 时朝左）。
     *
     * <p>不是 V 形 chevron：一根粗箭杆 + 一个直角三角形箭头，整块填充。尺寸全部按面板高
     * {@code h} 取比例 —— 总高 0.46h（三角半高 0.23h）、杆粗 0.13h、总长 0.30h、
     * 头部长 0.15h。厦门款（{@link XiamenDirectionArrow}）用同一个方法，两款的箭头形状完全一致。</p>
     *
     * @param x   占位区左边缘（箭头尖端在 {@code x} 或 {@code x + len}）
     * @param cy  箭头垂直中心（调用方传文字块中线，保证居中）
     * @param h   面板高（决定箭头尺寸）
     */
    static void drawArrow(final Graphics2D g, final Color color, final float x, final float cy,
                          final float h, final boolean rightward) {
        final float len = h * ARROW_LEN_RATIO;
        final float thick = Math.min(h * ARROW_THICK_RATIO, len * 0.6f);
        final float headHalf = h * ARROW_HEIGHT_RATIO * 0.5f;
        // 头部长 0.15h（略短于半高 → 头比 45° 更张开一些，整体仍是粗「➜」）。
        final float headLen = Math.min(h * ARROW_HEAD_LEN_RATIO, len * 0.7f);
        final float tipX = rightward ? x + len : x;
        final float backX = rightward ? tipX - headLen : tipX + headLen;
        final float tailX = rightward ? x : x + len;
        final Path2D.Float p = new Path2D.Float();
        p.moveTo(tailX, cy - thick / 2f);
        p.lineTo(backX, cy - thick / 2f);
        p.lineTo(backX, cy - headHalf);
        p.lineTo(tipX, cy);
        p.lineTo(backX, cy + headHalf);
        p.lineTo(backX, cy + thick / 2f);
        p.lineTo(tailX, cy + thick / 2f);
        p.closePath();
        g.setColor(color);
        g.fill(p);
        g.setStroke(new BasicStroke(1f));
    }
}
