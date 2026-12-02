// 深圳地铁版「往 XX 方向」段：中文「往X」+ 英文「To X」+ 线路色大圆角标（线路号 / 号线 / Line N）
// + 黑色「粗箭杆 + 粗 V 形 chevron」箭头（与厦门款、线路图、门上面板同一个形状，见 ChevronArrow）。
// 纯 AWT（不引用 MC / MTR 类型，可离线预览），与 ShenzhenRouteMap /
// ShenzhenDirectionPanel 是三套独立版式：线路图是站序条带，站名面板是本站/上下站，
// 这一张是“往终点站方向”。
//
// 版式（按用户给的版式图，比例全部以面板高 h 为基准）：
//   [往沙田]        [ 14 |号线 ]   ➜
//   [To ShaTian]    [    |Line 14]
//    · 中文 0.40h 粗体黑；英文 0.28×中文，居中对齐中文块
//    · 线路色圆角矩形高 0.55h、大圆角；号码 0.62×矩形高，右侧上下两行小字各 0.22~0.24
//    · 箭头：细杆 + 45° 方头 V（臂粗 = 杆粗），按实拍比例：总高 ≈ 0.9×字号、杆粗 ≈ 0.16×总高、
//      水平长 ≈ 1.10×总高 —— 比“往X”文字略矮、又细又长的一支
//    · 全体垂直居中（箭头对准文字块中线）；左边距 ≥0.06h，箭头尖端离右边 0.05h
package dev.js.mtrheadlight.xiamen;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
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

    /** 纹理高度上限；实际高度跟随 MTR 动态纹理分辨率，见 {@link #imgHeight()}。 */
    public static final int IMG_HEIGHT_MAX = 256;

    public static final int MAX_WIDTH = 4096;

    /** 当前纹理高度 = {@code min(256, 2^(MTR 分辨率 + 5))}。 */
    public static int imgHeight() {
        return DynamicTexScale.height(IMG_HEIGHT_MAX);
    }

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

    /** 箭头垂直总高 ÷ 中文字号（实拍：比“往XX”文字略矮一点）。 */
    public static final float ARROW_HEIGHT_RATIO = 0.90f;

    /** 箭杆 / V 臂粗细 ÷ 箭头总高（细杆：0.16×总高，实机看不再糊成一块黑）。 */
    public static final float ARROW_THICK_RATIO = 0.16f;

    /** 箭头水平长度 ÷ 箭头总高（1.10×总高：细而长的一支「➜」，箭杆一直拉到尾端）。 */
    public static final float ARROW_LEN_RATIO = 1.10f;

    private ShenzhenDirectionArrow() {
    }

    /** 箭头水平长度（按中文字号换算）：字号 × {@link #ARROW_HEIGHT_RATIO} × {@link #ARROW_LEN_RATIO}。 */
    public static float arrowLength(final float textSize) {
        return textSize * ARROW_HEIGHT_RATIO * ARROW_LEN_RATIO;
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
        // 旧签名 = 白底（玻璃 / 离线预览）。
        return paint(terminalCjk, terminalEn, lineRgb, lineNumber, direction, aspectRatio, false);
    }

    /**
     * @param transparent {@code true} = 不铺白底（吊板：透明底）；{@code false} = 整图铺不透明纯白（玻璃）
     */
    public static BufferedImage paint(final String terminalCjk, final String terminalEn,
                                      final int lineRgb, final String lineNumber,
                                      final int direction, final float aspectRatio,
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
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                    RenderingHints.VALUE_STROKE_PURE);
            // 吊板用透明画布：不预填任何颜色（尤其不能填黑 —— 抗锯齿会沿边缘发黑边）。
            if (!transparent) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, width, height);
            }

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

            final String number = lineNumber == null ? "" : lineNumber.trim();
            final String cjk = terminalCjk == null ? "" : terminalCjk.trim();
            final String en = terminalEn == null ? "" : terminalEn.trim();
            final String line1 = cjk.isEmpty() ? "往 终点站" : "往" + cjk;
            final String line2 = en.isEmpty() ? "" : "To " + en;

            final Font cjkBase = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
            final Font enBase = XiamenStripPainter.font().deriveFont(Font.PLAIN, 100f);

            // ---- 尺寸：先按版式比例，宽度放不下时整体等比缩（最多迭代 4 次）----
            // 方向 3 的两端箭头都跟着整组走：左箭头紧贴文字块左侧、右箭头紧贴色标右侧 ——
            // 不再把左箭头钉死在面板左边距上（实机看就是「左箭头不跟文字块对齐」）。
            final boolean groupArrow = mirrored ? arrowLeft : arrowRight;
            final boolean fixedLeftArrow = arrowLeft && !mirrored;
            float cjkSize = h * CJK_RATIO;
            float badgeH = h * BADGE_RATIO;
            // 箭头尺寸跟中文字号走：总高 0.90×字号、杆粗 0.22×总高、水平长 0.55×总高。
            float arrowLen = arrowLength(cjkSize);
            final float avail = Math.max(16f, width - ml - mr);
            float textW = 0f;
            float badgeW = 0f;
            float lead = 0f;
            float groupW = 0f;
            for (int iter = 0; iter < 4; iter++) {
                final Font cjkFont = cjkBase.deriveFont(cjkSize);
                final Font enFont = enBase.deriveFont(cjkSize * EN_RATIO);
                final float cjkW = textWidth(g, cjkFont, line1);
                final float enW = line2.isEmpty() ? 0f : textWidth(g, enFont, line2);
                textW = Math.max(cjkW, enW);
                badgeW = number.isEmpty() ? 0f : badgeWidth(g, badgeH, number);
                arrowLen = arrowLength(cjkSize);
                lead = fixedLeftArrow ? arrowLen + gapBadge : 0f;
                groupW = lead + textW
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
            final float groupX = ml + Math.max(0f, (avail - groupW) * 0.42f);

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
                // [←][文字][色标][→] —— 方向 3 时左箭头就在文字块左边，和右箭头一起夹住整块内容
                textLeft = groupX + lead;
                textRight = textLeft + textW;
                badgeX = badgeW > 0f ? textRight + gapText : textRight;
                arrowX = badgeX + badgeW + (groupArrow ? gapBadge : 0f);
            }

            // ---- 方向箭头（细杆 + 45° 方头 V，垂直居中于文字块）----
            if (fixedLeftArrow) {
                drawArrow(g, Color.BLACK, groupX, textCenterY, cjkSize, false);
            }
            if (arrowRight && !mirrored) {
                drawArrow(g, Color.BLACK, arrowX, textCenterY, cjkSize, true);
            }
            if (mirrored && arrowLeft) {
                drawArrow(g, Color.BLACK, arrowX, textCenterY, cjkSize, false);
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
     * 独立方向箭头（细杆 + 45° 方头 V，{@code rightward = false} 时整支左右镜像）。
     *
     * <p>形状由 {@link ChevronArrow#paintStandalone} 给出，尺寸按<b>文字高度</b>而不是面板高换算：
     * 垂直总高 0.90×字号、杆粗 / 臂粗 0.16×总高、水平长 1.10×总高 —— 比“往XX”文字略矮、又细又长的一支。</p>
     *
     * @param x        占位区左边缘（右行时箭尖在 {@code x + 长度}，左行时箭尖在 {@code x}）
     * @param cy       箭头垂直中心（调用方传文字块中线，保证居中）
     * @param textSize 中文字号（决定箭头尺寸）
     */
    static void drawArrow(final Graphics2D g, final Color color, final float x, final float cy,
                          final float textSize, final boolean rightward) {
        final float len = arrowLength(textSize);
        final float arrowH = textSize * ARROW_HEIGHT_RATIO;
        final float tipX = rightward ? x + len : x;
        ChevronArrow.paintStandalone(g, color, tipX, cy, arrowH,
                ARROW_THICK_RATIO, ARROW_LEN_RATIO, rightward);
    }
}
