// 厦门地铁版「往 XX 方向」段：左侧「下一站：X」（中英两行、左对齐）、右侧「X方向」（中英两行、
// 右对齐）、最右一个黑色「粗箭杆 + 粗 V 形 chevron」箭头（与深圳款同一个形状，见 ChevronArrow）。
// 纯 AWT（不引用 MC / MTR 类型，可离线预览）。
//
// 版式（按用户给的版式图，比例以面板高 h 为基准）：
//   下一站：杏林湾                                     凤林方向   ➜
//   Next station：Xinglinwan                            To Fenglin
//    · 中文 0.30h 粗体黑；英文 0.14h
//    · 左块左对齐、右块右对齐；两块在同一行里、垂直居中
//    · 箭头：细杆 + 45° 方头 V（与 ShenzhenDirectionArrow#drawArrow 同一份形状），
//      总高 ≈ 0.9×中文字号、杆粗 ≈ 0.16×总高、水平长 ≈ 1.10×总高，垂直居中于文字块；
//      文字块与箭头之间留 0.05h，箭头尖端离右边 0.05h
package dev.js.mtrheadlight.xiamen;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * 「往 &lt;终点站&gt; 方向」段（厦门款式）。
 *
 * <p>版式（右行 / 0 / 2 / 3）：{@code 下一站：杏林湾 / Next station：Xinglinwan   凤林方向 / To Fenglin  ➜}</p>
 * <p>版式（左行 / 1）：整块左右镜像 —— 箭头在最左朝左，「凤林方向」块在左，「下一站」块在最右。</p>
 *
 * <p>方向档位（MTR {@code ARROW_DIRECTION}）：0 = 不画箭头；1 = 左侧朝左（整版镜像）；
 * 2 = 右侧朝右；3 = 两端各一个。</p>
 *
 * @see ShenzhenDirectionArrow 深圳款（往X + 线路号圆角标 + 箭头）
 */
public final class XiamenDirectionArrow {

    /** 纹理高度上限；实际高度跟随 MTR 动态纹理分辨率，见 {@link #imgHeight()}。 */
    public static final int IMG_HEIGHT_MAX = 256;

    public static final int MAX_WIDTH = 4096;

    /** 当前纹理高度 = {@code min(256, 2^(MTR 分辨率 + 5))}。 */
    public static int imgHeight() {
        return DynamicTexScale.height(IMG_HEIGHT_MAX);
    }

    private static final int TEXT_DARK = 0x111111;

    /** 左边距 / 右边距（箭头尖端离边缘），与深圳款同一档。 */
    public static final float MARGIN_LEFT = 0.06f;
    public static final float MARGIN_RIGHT = 0.05f;

    /** 中文行字号 ÷ h。 */
    public static final float CJK_RATIO = 0.30f;

    /** 英文行字号 ÷ h。 */
    public static final float EN_RATIO = 0.14f;

    /** 箭头长度：与深圳款同一个换算（按中文字号：总高 0.90×字号 × 长 1.10）。 */
    public static final float ARROW_LEN_RATIO = ShenzhenDirectionArrow.ARROW_LEN_RATIO;

    private XiamenDirectionArrow() {
    }

    /**
     * 画一张厦门款「往 XX 方向」段。
     *
     * @param terminalCjk 终点站中文（MTR 的 destination = 线路终点站），写成「X方向」
     * @param terminalEn  终点站英文（{@code To X}）
     * @param nextCjk     下一站中文
     * @param nextEn      下一站英文
     * @param lineRgb     线路色 {@code 0xRRGGBB}（本版式文字 / 箭头为黑色，色值保留给未来强调色）
     * @param direction   MTR 的 {@code ARROW_DIRECTION} 原值：0/1/2/3
     * @param aspectRatio 面板的 宽/高
     */
    public static BufferedImage paint(final String terminalCjk, final String terminalEn,
                                      final String nextCjk, final String nextEn,
                                      final int lineRgb, final int direction,
                                      final float aspectRatio) {
        // 旧签名 = 白底（玻璃 / 离线预览）。
        return paint(terminalCjk, terminalEn, nextCjk, nextEn, lineRgb, direction, aspectRatio, false);
    }

    /**
     * @param transparent {@code true} = 不铺白底（吊板：透明底）；{@code false} = 整图铺不透明纯白（玻璃）
     */
    public static BufferedImage paint(final String terminalCjk, final String terminalEn,
                                      final String nextCjk, final String nextEn,
                                      final int lineRgb, final int direction,
                                      final float aspectRatio, final boolean transparent) {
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

            final int dir = direction & 0x3;
            final boolean arrowLeft = dir == 1 || dir == 3;
            final boolean arrowRight = dir == 2 || dir == 3;
            // 1（向左）时整块布局镜像：箭头在左、方向块在左、下一站块在最右。
            final boolean mirrored = dir == 1;

            final float h = height;
            final float ml = h * MARGIN_LEFT;
            final float mr = h * MARGIN_RIGHT;
            final float gapBadge = h * 0.05f;   // 文字块 → 箭头
            final float gapMin = h * 0.05f;

            final String next = nextCjk == null ? "" : nextCjk.trim();
            final String nextEnText = nextEn == null ? "" : nextEn.trim();
            final String terminal = terminalCjk == null ? "" : terminalCjk.trim();
            final String terminalEnText = terminalEn == null ? "" : terminalEn.trim();

            final String nextLine1 = next.isEmpty() ? "下一站" : "下一站：" + next;
            final String nextLine2 = nextEnText.isEmpty() ? "" : "Next station：" + nextEnText;
            final String dirLine1 = terminal.isEmpty() ? "终点站方向" : terminal + "方向";
            final String dirLine2 = terminalEnText.isEmpty() ? "" : "To " + terminalEnText;

            // 左右两块：默认 左 = 下一站、右 = 方向；镜像时对调。
            final String leftLine1 = mirrored ? dirLine1 : nextLine1;
            final String leftLine2 = mirrored ? dirLine2 : nextLine2;
            final String rightLine1 = mirrored ? nextLine1 : dirLine1;
            final String rightLine2 = mirrored ? nextLine2 : dirLine2;

            final Font cjkBase = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
            final Font enBase = XiamenStripPainter.font().deriveFont(Font.PLAIN, 100f);

            // ---- 尺寸：宽度不够时两块一起等比缩 ----
            float cjkSize = h * CJK_RATIO;
            float enSize = h * EN_RATIO;
            // 箭头尺寸跟中文字号走（与深圳款同一套换算）：先按初始字号预留占位。
            float arrowLen = ShenzhenDirectionArrow.arrowLength(cjkSize);
            final int arrows = (arrowLeft ? 1 : 0) + (arrowRight ? 1 : 0);
            final float avail = Math.max(16f, width - ml - mr
                    - arrows * (gapBadge + arrowLen));
            float leftW = 0f;
            float rightW = 0f;
            for (int iter = 0; iter < 4; iter++) {
                final Font cjkFont = cjkBase.deriveFont(cjkSize);
                final Font enFont = enBase.deriveFont(enSize);
                leftW = Math.max(textWidth(g, cjkFont, leftLine1),
                        textWidth(g, enFont, leftLine2));
                rightW = Math.max(textWidth(g, cjkFont, rightLine1),
                        textWidth(g, enFont, rightLine2));
                final float total = leftW + gapMin + rightW;
                if (total <= avail) {
                    break;
                }
                final float k = avail / total;
                cjkSize = Math.max(6f, cjkSize * k);
                enSize = Math.max(4f, enSize * k);
            }

            // 字号缩过之后箭头跟着缩（不额外放大），占位与实际绘制一致。
            arrowLen = ShenzhenDirectionArrow.arrowLength(cjkSize);

            final Font cjkFont = cjkBase.deriveFont(cjkSize);
            final Font enFont = enBase.deriveFont(enSize);
            final FontMetrics cjkFm = g.getFontMetrics(cjkFont);
            final FontMetrics enFm = g.getFontMetrics(enFont);

            final float contentLeft = ml + (arrowLeft ? gapBadge + arrowLen : 0f);
            final float contentRight = width - mr - (arrowRight ? gapBadge + arrowLen : 0f);
            final float leftX = contentLeft;
            final float rightX = contentRight;

            // ---- 两行文字：同一基线，整块垂直居中；箭头按墨迹中线对齐 ----
            final float totalTextH = cjkFm.getHeight() + enFm.getHeight() * 0.92f;
            final float top = h * 0.5f - totalTextH / 2f;
            final float line1Baseline = top + cjkFm.getAscent();
            final float line2Baseline = top + cjkFm.getHeight() * 0.92f + enFm.getAscent();
            final float inkBottom = (rightLine2.isEmpty() && leftLine2.isEmpty())
                    ? line1Baseline + cjkFm.getDescent()
                    : line2Baseline + enFm.getDescent();
            final float textCenterY = (top + inkBottom) / 2f;

            // ---- 方向箭头（细杆 + 45° 方头 V，与深圳款同一形状；尖端离边 MARGIN_RIGHT）----
            if (arrowLeft) {
                ShenzhenDirectionArrow.drawArrow(g, Color.BLACK, ml, textCenterY, cjkSize, false);
            }
            if (arrowRight) {
                ShenzhenDirectionArrow.drawArrow(g, Color.BLACK, contentRight + gapBadge,
                        textCenterY, cjkSize, true);
            }

            drawBlock(g, cjkFont, cjkFm, enFont, enFm, leftLine1, leftLine2,
                    leftX, true, line1Baseline, line2Baseline);
            drawBlock(g, cjkFont, cjkFm, enFont, enFm, rightLine1, rightLine2,
                    rightX, false, line1Baseline, line2Baseline);

            // lineRgb 目前不参与绘制（版式图是纯黑文字 + 黑箭头），参数保留以便将来做强调色。
        } finally {
            g.dispose();
        }
        return image;
    }

    /** 一块两行文字（中文行 + 小字英文行），{@code leftAligned = false} 时右对齐到 {@code edge}。 */
    private static void drawBlock(final Graphics2D g, final Font cjkFont, final FontMetrics cjkFm,
                                  final Font enFont, final FontMetrics enFm,
                                  final String line1, final String line2,
                                  final float edge, final boolean leftAligned,
                                  final float line1Baseline, final float line2Baseline) {
        final float w1 = cjkFm.stringWidth(line1);
        final float x1 = leftAligned ? edge : edge - w1;
        g.setColor(new Color(TEXT_DARK));
        g.setFont(cjkFont);
        g.drawString(line1, x1, line1Baseline);
        if (line2 != null && !line2.isEmpty()) {
            final float w2 = enFm.stringWidth(line2);
            final float x2 = leftAligned ? edge : edge - w2;
            g.setFont(enFont);
            g.drawString(line2, x2, line2Baseline);
        }
    }

    private static float textWidth(final Graphics2D g, final Font font, final String text) {
        return text == null || text.isEmpty() ? 0f : g.getFontMetrics(font).stringWidth(text);
    }
}
