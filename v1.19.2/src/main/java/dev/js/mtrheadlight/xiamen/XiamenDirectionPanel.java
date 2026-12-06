// 吊板/玻璃上那块“方向面板”的纯 AWT 绘制（不引用任何 MC / MTR 类型，可离线预览）。
package dev.js.mtrheadlight.xiamen;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * 吊板（{@code RenderPSDTop}）/ 半高玻璃（{@code RenderAPGGlass}）上、门/玻璃那一格画的面板。
 *
 * <h2>为什么不沿用 MTR 那张</h2>
 * <p>MTR 这块面板走 {@code RenderRouteBase#render} 的 {@code RenderType.STATION_NAME} /
 * {@code ARROW} 分支 → {@code RouteMapGenerator#generateDirectionArrow}：左侧一个线路色圆，
 * 圆里写 <b>站台号</b>，目的地在圆的右边<b>左对齐</b>；两侧还各有一个<b>小黑箭头</b>。</p>
 *
 * <h2>v7 版式（2026-11-12：彻底不画方向小箭头）</h2>
 * <pre>
 *        集美软件园                 ← 当前站中文（0.385×高度）
 *     Jimei Software Park             ← 英文（中文的 0.41）
 * </pre>
 * <ul>
 *   <li><b>写当前站名</b>，中英文两行，在整幅宽度里水平居中；</li>
 *   <li>没有站台号圆；</li>
 *   <li><b>没有任何箭头</b>（v7 用户明确要求：“删掉所有黑色小箭头”）：MTR 的
 *       {@code ARROW_DIRECTION} 四个形态（0/1/2/3）<b>画出来完全一样</b> ——
 *       {@code hasLeft / hasRight} 仍然照收，但<b>只用于日志</b>，不再画一笔；</li>
 *   <li>v5：<b>英文行自己再按宽度收一次</b>（v4 只缩中文，长站名时英文会顶出面板两边），
 *       两行的总高也会被夹在面板高度内 —— 最长站名 + 最长英文也出不去。</li>
 * </ul>
 *
 * <p>尺寸以图片高度 h 为基准，宽度 = h × 面板宽高比，最终由 MTR 拉伸到面板面。</p>
 */
public final class XiamenDirectionPanel {

    /** 纹理高度（像素）。宽度 = 高度 × 面板宽高比。 */
    public static final int IMG_HEIGHT = 256;

    /** 纹理宽度上限。 */
    public static final int MAX_WIDTH = 8192;

    /** 左右内边距 / 高度。 */
    public static final float PAD_RATIO = 0.055f;

    /**
     * 中文行字号上限 / 高度：<b>0.385</b>（v5）。
     *
     * <p>v4 是 0.46 —— 用户反馈“吊板上的站名太大”，v5 缩 16%，两行都跟着小一档，
     * 站名上下也自然多出留白（吊板玻璃边框不会贴着字）。</p>
     */
    public static final float CJK_RATIO = 0.385f;

    /**
     * 英文行 / 中文行：<b>0.41</b>（v5）。
     *
     * <p>v4 是 0.42；v5 中文本身缩了 16%，英文再比中文小一档 —— 实拍里英文就是明显小一号的第二行。
     * 合下来英文行 0.41×0.385 ≈ 0.158×高度（v4 是 0.193，-18%）。</p>
     */
    public static final float EN_RATIO = 0.41f;

    /** 深色文字（与条带一致）。 */
    public static final int TEXT_DARK = 0x1A1A1A;

    /** 上一次绘制用到的尺寸（日志 / 报告用）。 */
    public static volatile int lastWidth;
    public static volatile int lastHeight;
    public static volatile int lastCjkSize;
    public static volatile int lastEnSize;
    /**
     * MTR 这次<b>要求</b>画的方向（{@code ARROW_DIRECTION} 拆出来的两位）。
     *
     * <p>v7 起这两个值<b>只进日志</b>：图上不画任何箭头，四个形态的位图内容完全一致。</p>
     */
    public static volatile boolean lastHasLeft;
    public static volatile boolean lastHasRight;

    private XiamenDirectionPanel() {
    }

    /** 不画任何箭头（v7 起四个形态都不画，默认态）。 */
    public static BufferedImage paint(final String cjk, final String en, final float aspectRatio) {
        return paint(cjk, en, aspectRatio, false, false);
    }

    /**
     * <b>本站站名板</b>（门洞正上方那一格）：中文大字在上、英文小字在下，整块水平 / 垂直居中。
     *
     * <p>版式与 {@link #paint(String, String, float, boolean, boolean)} 完全一致，只多一个底色开关：</p>
     * <ul>
     *   <li>{@code transparent = true} —— <b>透明底 + 黑字</b>：吊板（全高 PSD top）用，
     *       白板来自方块模型本身，贴图只叠文字，与 MTR 3.6 的
     *       {@code RouteMapGenerator#generateStationName}（背景填 0、渲染时 tint 黑）同观感；</li>
     *   <li>{@code transparent = false} —— 白底 + 黑字：半高玻璃（APG glass）用。</li>
     * </ul>
     *
     * <p>MTR 3.2.2（旧版）只有 {@code generateSingleRowStationName}：白底 + 单行、字偏在一边，
     * 直接贴到吊板上就是一块大白板 —— 所以站名段改由这里自绘。</p>
     */
    public static BufferedImage stationPlate(final String cjk, final String en, final float aspectRatio,
                                             final boolean transparent) {
        return paint(cjk, en, aspectRatio, false, false, transparent);
    }

    /**
     * 画一块面板（当前站名 + 英文站名两行，居中；<b>不画任何方向箭头</b>）。
     *
     * @param cjk         中文站名（{@code 集美软件园}，可空）
     * @param en          英文站名（{@code Jimei Software Park}，可空）
     * @param aspectRatio 面板 宽/高
     * @param hasLeft     MTR {@code ARROW_DIRECTION} 的 bit0（v7 起<b>只记日志</b>，不画）
     * @param hasRight    MTR {@code ARROW_DIRECTION} 的 bit1（同上；4 = 双向也只是日志）
     */
    public static BufferedImage paint(final String cjk, final String en, final float aspectRatio,
                                      final boolean hasLeft, final boolean hasRight) {
        return paint(cjk, en, aspectRatio, hasLeft, hasRight, false);
    }

    /**
     * 统一实现：{@code transparent = true} 不铺底色（吊板站名板），{@code false} 铺不透明纯白（旧行为 / 玻璃）。
     */
    private static BufferedImage paint(final String cjk, final String en, final float aspectRatio,
                                       final boolean hasLeft, final boolean hasRight,
                                       final boolean transparent) {
        if (!(aspectRatio > 0.05f)) {
            return null;
        }
        int height = IMG_HEIGHT;
        int width = Math.max(height, Math.round(height * aspectRatio));
        if (width > MAX_WIDTH) {
            height = Math.max(48, Math.round(height * (float) MAX_WIDTH / width));
            width = MAX_WIDTH;
        }
        if (width < 16 || height < 16) {
            return null;
        }

        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

            // 底色：玻璃 = 不透明纯白；吊板 = 透明（白板由方块模型出，贴图只叠文字）。
            if (!transparent) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, width, height);
            }

            final int pad = Math.max(2, Math.round(height * PAD_RATIO));

            // ---- v7：不画任何方向箭头（用户指定“删掉所有黑色小箭头”）----
            // MTR 的 ARROW_DIRECTION（0/1/2/3）仍旧按原样传进来，但图上不再占位置：
            // 文字区 = 整幅宽度（左右各留 pad），四个形态画出来完全一样。

            // ---- 文字：当前站中文一行 + 英文一行，整块水平 / 垂直居中 ----
            final String line = cjk == null ? "" : cjk.trim();
            final String enText = en == null ? "" : en.trim();
            if (line.isEmpty() && enText.isEmpty()) {
                lastHasLeft = hasLeft;
                lastHasRight = hasRight;
                return image;
            }

            final int left = pad;
            final int avail = Math.max(8, width - pad * 2);

            final Font ref = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
            final int cjkW100 = line.isEmpty() ? 0 : g.getFontMetrics(ref).stringWidth(line);
            final int enW100 = enText.isEmpty() ? 0 : g.getFontMetrics(ref).stringWidth(enText);

            // v5：中文 0.385×高度（v4 是 0.46，-16%）；英文 0.40×中文（v4 是 0.42，再小一档）。
            float cjkSize = Math.max(7f, height * CJK_RATIO);
            if (cjkW100 > 0) {
                cjkSize = Math.min(cjkSize, 100.0f * avail / cjkW100);
            }
            float enSize = cjkSize * EN_RATIO;
            if (enW100 > 0) {
                // v5：英文行自己也按宽度收一次 —— v4 只缩中文，长站名（Xiamen North Railway Station）
                // 的英文会直接顶出面板左右两边。
                enSize = Math.min(enSize, 100.0f * avail / enW100);
            }
            if (line.isEmpty()) {
                // 只有英文时，以英文为准（中文那一档不参与）。
                cjkSize = Math.max(7f, enSize / EN_RATIO);
            }
            cjkSize = Math.max(7f, cjkSize);
            enSize = Math.max(5f, enSize);

            Font cjkFont = ref.deriveFont(cjkSize);
            Font enFont = ref.deriveFont(Font.PLAIN, enSize);
            FontMetrics cjkFm = g.getFontMetrics(cjkFont);
            FontMetrics enFm = g.getFontMetrics(enFont);
            int totalH = (line.isEmpty() ? 0 : cjkFm.getHeight())
                    + (enText.isEmpty() ? 0 : enFm.getHeight());
            // v5：两行加起来也必须塞进面板高度（v4 只管宽度，窄面板上会顶到上下边框）。
            final int availH = Math.max(8, height - pad * 2);
            if (totalH > availH) {
                final float k = (float) availH / (float) totalH;
                cjkSize = Math.max(6f, cjkSize * k);
                enSize = Math.max(5f, enSize * k);
                cjkFont = ref.deriveFont(cjkSize);
                enFont = ref.deriveFont(Font.PLAIN, enSize);
                cjkFm = g.getFontMetrics(cjkFont);
                enFm = g.getFontMetrics(enFont);
                totalH = (line.isEmpty() ? 0 : cjkFm.getHeight())
                        + (enText.isEmpty() ? 0 : enFm.getHeight());
            }
            final int cjkW = line.isEmpty() ? 0 : cjkFm.stringWidth(line);
            final int enW = enText.isEmpty() ? 0 : enFm.stringWidth(enText);
            final int blockTop = (height - totalH) / 2;

            g.setColor(new Color(TEXT_DARK));
            int y = blockTop;
            if (!line.isEmpty()) {
                g.setFont(cjkFont);
                g.drawString(line, left + (avail - cjkW) / 2f, y + cjkFm.getAscent());
                y += cjkFm.getHeight();
            }
            if (!enText.isEmpty()) {
                g.setFont(enFont);
                g.drawString(enText, left + (avail - enW) / 2f, y + enFm.getAscent());
            }

            lastWidth = width;
            lastHeight = height;
            lastCjkSize = Math.round(cjkSize);
            lastEnSize = Math.round(enSize);
            lastHasLeft = hasLeft;
            lastHasRight = hasRight;
        } finally {
            g.dispose();
        }
        return image;
    }
    /**
     * 深圳地铁版「门上方」面板：本站站名居中，左上一站（灰）、右下一站（黑），
     * 下方一条线路带（左灰 = 已过区间，右线路色 + 箭头 = 行进方向），本站画实心红点。
     *
     * <p>尺寸全部以面板高度 h 为基准，最终由 MTR 拉伸到面板面。
     */
    public static BufferedImage paintShenzhen(final String curCjk, final String curEn,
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
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);

            final int pad = Math.max(2, Math.round(height * PAD_RATIO));
            final int lineY = Math.round(height * 0.72f);
            final int stroke = Math.max(2, Math.round(height * 0.028f));
            final int leftX = Math.round(width * 0.08f);
            final int rightX = Math.round(width * 0.92f);
            final int midX = width / 2;
            final int radius = Math.max(3, Math.round(height * 0.038f));

            // ---- 线路带：左灰（已过） / 右线路色（前方）
            g.setStroke(new java.awt.BasicStroke(stroke, java.awt.BasicStroke.CAP_BUTT,
                    java.awt.BasicStroke.JOIN_MITER));
            g.setColor(new Color(0xB0, 0xB0, 0xB0));
            g.drawLine(leftX, lineY, midX, lineY);
            final Color lineColor = new Color((lineRgb >> 16) & 0xFF, (lineRgb >> 8) & 0xFF, lineRgb & 0xFF);
            g.setColor(lineColor);
            g.drawLine(midX, lineY, rightX - radius, lineY);

            // ---- 右端箭头（线路色）
            final int ah = Math.max(4, Math.round(height * 0.045f));
            final int ax = rightX - radius - Math.round(height * 0.02f);
            g.setColor(lineColor);
            g.fillPolygon(new int[] {ax, ax - ah, ax - ah}, new int[] {lineY, lineY - ah / 2, lineY + ah / 2}, 3);

            // ---- 站点圆：两端空心（描边灰）、本站实心红
            g.setStroke(new java.awt.BasicStroke(Math.max(2, stroke / 2)));
            g.setColor(new Color(0xB0, 0xB0, 0xB0));
            g.drawOval(leftX - radius, lineY - radius, radius * 2, radius * 2);
            g.drawOval(rightX - radius, lineY - radius, radius * 2, radius * 2);
            g.setColor(new Color(0xE0, 0x1B, 0x1B));
            g.fillOval(midX - radius, lineY - radius, radius * 2, radius * 2);

            // ---- 文字：本站（居中，黑） / 上一站（左，灰） / 下一站（右，黑）
            final Font base = XiamenStripPainter.font().deriveFont(Font.BOLD, 100f);
            drawFit(g, curCjk, base, Math.round(height * 0.26f),
                    Math.round(width * 0.30f), Math.round(width * 0.40f), Math.round(height * 0.06f),
                    Math.round(height * 0.30f), TEXT_DARK, true);
            drawFit(g, curEn, base.deriveFont(Font.PLAIN, 100f), Math.round(height * 0.105f),
                    Math.round(width * 0.34f), Math.round(width * 0.40f), Math.round(height * 0.34f),
                    Math.round(height * 0.40f), TEXT_DARK, true);
            drawFit(g, prevCjk, base, Math.round(height * 0.135f),
                    Math.round(width * 0.20f), Math.round(width * 0.02f), Math.round(height * 0.50f),
                    Math.round(height * 0.58f), 0x8A8A8A, false);
            drawFit(g, prevEn, base.deriveFont(Font.PLAIN, 100f), Math.round(height * 0.075f),
                    Math.round(width * 0.20f), Math.round(width * 0.02f), Math.round(height * 0.58f),
                    Math.round(height * 0.63f), 0x8A8A8A, false);
            drawFit(g, nextCjk, base, Math.round(height * 0.15f),
                    Math.round(width * 0.22f), Math.round(width * 0.78f), Math.round(height * 0.48f),
                    Math.round(height * 0.57f), TEXT_DARK, false);
            drawFit(g, nextEn, base.deriveFont(Font.PLAIN, 100f), Math.round(height * 0.08f),
                    Math.round(width * 0.22f), Math.round(width * 0.78f), Math.round(height * 0.57f),
                    Math.round(height * 0.62f), TEXT_DARK, false);

            // ---- 上一站 / 下一站 标注（圆下方）
            drawFit(g, "上一站", base, Math.round(height * 0.075f), Math.round(width * 0.14f),
                    Math.round(width * 0.01f), Math.round(height * 0.80f), Math.round(height * 0.88f),
                    0x8A8A8A, true);
            drawFit(g, "Previous Station", base.deriveFont(Font.PLAIN, 100f), Math.round(height * 0.055f),
                    Math.round(width * 0.20f), Math.round(width * 0.01f), Math.round(height * 0.88f),
                    Math.round(height * 0.94f), 0x8A8A8A, true);
            drawFit(g, "下一站", base, Math.round(height * 0.075f), Math.round(width * 0.14f),
                    Math.round(width * 0.85f), Math.round(height * 0.80f), Math.round(height * 0.88f),
                    TEXT_DARK, true);
            drawFit(g, "Next Station", base.deriveFont(Font.PLAIN, 100f), Math.round(height * 0.055f),
                    Math.round(width * 0.20f), Math.round(width * 0.79f), Math.round(height * 0.88f),
                    Math.round(height * 0.94f), TEXT_DARK, true);
        } finally {
            g.dispose();
        }
        return image;
    }

    /** 把一行字塞进给定矩形：字号从 max 往下收，直到宽度放得下。 */
    private static void drawFit(final Graphics2D g, final String text, final Font base, final int maxSize,
                                final int boxWidth, final int boxLeft, final int boxTop, final int boxBottom,
                                final int rgb, final boolean centered) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        float size = maxSize;
        int textWidth = g.getFontMetrics(base.deriveFont(size)).stringWidth(text);
        if (textWidth > 0 && textWidth > boxWidth) {
            size = Math.max(5f, size * (float) boxWidth / textWidth);
        }
        final Font font = base.deriveFont(size);
        final FontMetrics fm = g.getFontMetrics(font);
        final int h = boxBottom - boxTop;
        if (fm.getHeight() > h) {
            size = Math.max(5f, size * (float) h / fm.getHeight());
        }
        final Font fit = base.deriveFont(size);
        final FontMetrics fitFm = g.getFontMetrics(fit);
        final int w = fitFm.stringWidth(text);
        final int x = centered ? boxLeft + (boxWidth - w) / 2 : boxLeft;
        g.setFont(fit);
        g.setColor(new Color(rgb));
        g.drawString(text, x, boxTop + (h + fitFm.getAscent() - fitFm.getDescent()) / 2);
    }
}
