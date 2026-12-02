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
 * <p>换乘标分两种：<b>有线路号</b> = 大号数字 + 右侧「号线 / Line N」；<b>无线路号</b>（如「单轨线」）
 * = 中文短名 / 英文名两行，标宽不超过图宽的 22%，不会再画成一条长色块。</p>
 *
 * <p>和厦门那套（{@link XiamenStripPainter}）是<b>两套独立实现</b>：厦门的换乘标是一排小标签，
 * 深圳是圆角矩形 + 大号数字，版式不同，所以不共用绘制代码。
 */
public final class ShenzhenRouteMap {

    /** 纹理高度上限。实际高度跟随 MTR 动态纹理分辨率，见 {@link #imgHeight()}。 */
    public static final int IMG_HEIGHT_MAX = 320;
    public static final int MAX_WIDTH = 4096;

    /** 当前纹理高度 = {@code min(320, 2^(MTR 分辨率 + 5))}。 */
    public static int imgHeight() {
        return DynamicTexScale.height(IMG_HEIGHT_MAX);
    }

    private static final int TEXT_DARK = 0x1A1A1A;
    private static final int TEXT_GRAY = 0x6E6E6E;
    private static final int PASSED_GRAY = 0xB0B0B0;
    private static final int DOT_RED = 0xE01B1B;

    /** 无编号换乘标的宽度硬上限 = 图像宽度的 22%（再长就该缩字号，不能拉成一条长条）。 */
    private static final float NO_NUM_MAX_W_RATIO = 0.22f;

    /** 换乘标数据日志只打一次（每个 JVM）。 */
    private static final java.util.concurrent.atomic.AtomicBoolean BADGE_LOGGED =
            new java.util.concurrent.atomic.AtomicBoolean();

    private ShenzhenRouteMap() {
    }

    /**
     * @param cjk        站名（中文）
     * @param en         站名（英文）
     * @param current    当前站下标
     * @param lineRgb    线路色
     * @param interchanges 换乘站（可为 null）
     * @param direction  MTR 的 {@code ARROW_DIRECTION} 原值：
     *                   0 = 无方向指示（不镜像、不画箭头、不灰化已过站），
     *                   1 = 向左（站序反向 + 左端箭头 + 已过站在右），
     *                   2 = 向右（数据序 + 右端箭头 + 已过站在左），
     *                   3 = 两端（不镜像、不灰化，左右各一个箭头）
     */
    public static BufferedImage paint(final String[] cjk, final String[] en, final int current,
                                      final int lineRgb, final XiamenStripPainter.Interchange[] interchanges,
                                      final int direction, final float aspectRatio) {
        // 旧签名 = 白底（玻璃 / 离线预览），保持既有行为。
        return paint(cjk, en, current, lineRgb, interchanges, direction, aspectRatio, false);
    }

    /**
     * @param transparent {@code true} = 不铺白底（吊板：透明底，只留线路 / 文字 / 色块）；
     *                    {@code false} = 整图铺不透明纯白（玻璃）
     */
    public static BufferedImage paint(final String[] cjk, final String[] en, final int current,
                                      final int lineRgb, final XiamenStripPainter.Interchange[] interchanges,
                                      final int direction, final float aspectRatio,
                                      final boolean transparent) {
        if (cjk == null || cjk.length < 2 || !(aspectRatio > 0.05f)) {
            return null;
        }
        int height = imgHeight();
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
            // 吊板用透明画布：不预填任何颜色（尤其不能填黑 —— 抗锯齿会沿边缘发黑边）。
            if (!transparent) {
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, width, height);
            }

            final int n = cjk.length;
            final int pad = Math.max(6, Math.round(width * 0.045f));
            final int bandY = Math.round(height * 0.60f);
            final int thick = Math.max(3, Math.round(height * 0.042f));
            final int radius = Math.max(4, Math.round(height * 0.046f));
            final Color lineColor = new Color((lineRgb >> 16) & 0xFF, (lineRgb >> 8) & 0xFF,
                    lineRgb & 0xFF);
            final int dir = direction & 0x3;
            // 只有「1 = 向左」才镜像站序；0 / 2 / 3 都保持数据顺序。
            final boolean mirrored = dir == 1;
            // 只有 1 / 2 区分已过站；0 / 3 整条线路色、站名不变灰。
            final boolean showPassed = dir == 1 || dir == 2;
            final boolean arrowLeft = dir == 1 || dir == 3;
            final boolean arrowRight = dir == 2 || dir == 3;

            final int fromX = pad + radius;
            final int toX = width - pad - radius;
            final float step = (float) (toX - fromX) / (float) (n - 1);
            // 数据顺序从左到右；方向 1 时整体镜像（站名跟着翻）
            final int[] xs = new int[n];
            for (int i = 0; i < n; i++) {
                final int logical = mirrored ? (n - 1 - i) : i;
                xs[logical] = Math.round(fromX + step * i);
            }

            // ---- 线路带 + 终点箭头（4 档：0 不画 / 1 左端 / 2 右端 / 3 两端）
            // 箭头：箭头就是线路本身拐弯 —— 臂粗 = 杆粗 = 线路带宽 thick，两条 45° 臂、方头。
            // 线路带画到 V 的<b>内凹口</b>（箭尖内缩 √2×thick），接缝是一条直线，没有台阶。
            final float arrowT = Math.max(2f, thick);
            final float arrowSpan = arrowT * 1.7f;
            final int arrowNotch = Math.round(ChevronArrow.notchInset(arrowT));
            final int leftCx = xs[minIndex(xs)];
            final int rightCx = xs[maxIndex(xs)];
            // 箭尖顶着端点圆的外沿：左端箭尖朝左、右端箭尖朝右
            final int leftTipX = leftCx + radius + 2;
            final int rightTipX = rightCx - radius - 2;
            final int lineLeft = arrowLeft ? leftTipX + arrowNotch : leftCx;
            final int lineRight = arrowRight ? rightTipX - arrowNotch : rightCx;

            g.setStroke(new BasicStroke(thick, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
            final int curX = xs[current];
            if (!showPassed) {
                // 0 / 3：不分已过站，整条线路色
                g.setColor(lineColor);
                g.drawLine(lineLeft, bandY, lineRight, bandY);
            } else if (mirrored) {
                // 1 向左：已过区间在右（灰），行进方向在左（线路色）
                g.setColor(new Color(PASSED_GRAY));
                g.drawLine(curX, bandY, lineRight, bandY);
                g.setColor(lineColor);
                g.drawLine(lineLeft, bandY, curX, bandY);
            } else {
                // 2 向右：已过区间在左（灰），行进方向在右（线路色）
                g.setColor(new Color(PASSED_GRAY));
                g.drawLine(lineLeft, bandY, curX, bandY);
                g.setColor(lineColor);
                g.drawLine(curX, bandY, lineRight, bandY);
            }

            if (arrowLeft) {
                drawChevron(g, lineColor, lineLeft, leftTipX, bandY, arrowT, arrowSpan, false);
            }
            if (arrowRight) {
                drawChevron(g, lineColor, lineRight, rightTipX, bandY, arrowT, arrowSpan, true);
            }

            // ---- 站点圆
            for (int i = 0; i < n; i++) {
                final int cx = xs[i];
                g.setColor(Color.WHITE);
                g.fillOval(cx - radius, bandY - radius, radius * 2, radius * 2);
                if (i == current) {
                    final int dot = radius + Math.max(1, Math.round(thick * 0.30f));
                    g.setColor(new Color(DOT_RED));
                    g.fillOval(cx - dot, bandY - dot, dot * 2, dot * 2);
                }
                final boolean ringPassed = showPassed && i < current;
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
                    final boolean swapPassed = showPassed && idx < current;
                    drawInterchangeRow(g, xs[idx], bandY, radius,
                            entry.getValue(), height, width,
                            swapPassed ? new Color(PASSED_GRAY) : lineColor,
                            swapPassed);
                }
            }

            // ---- 站名：45° 斜排、圆形上方
            drawNames(g, xs, cjk, en, bandY - radius - Math.round(height * 0.12f), height, current,
                    showPassed);
        } finally {
            g.dispose();
        }
        return image;
    }

    /** 一个换乘站：站圆下垂一条引线，下面把该站全部换乘线路的标横向排开。 */
    private static void drawInterchangeRow(final Graphics2D g, final int cx, final int bandY,
                                           final int radius,
                                           final java.util.List<XiamenStripPainter.Interchange> swaps,
                                           final int height, final int imageWidth,
                                           final Color lineColor, final boolean passed) {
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

        // 标宽硬上限 = 图宽的 22%。数字标 / 无编号标都走这一个上限，
        // 「量宽度」与「画色块」在 {@link #drawBadge} 里是同一份计算结果，不会再各算一套。
        final int maxBadgeW = Math.max(boxH * 3, Math.round(imageWidth * NO_NUM_MAX_W_RATIO));
        logBadgesOnce(swaps, imageWidth);

        // 竖着排：每条换乘线路一个标，自上而下堆叠，全部以站心中线对齐
        for (int i = 0; i < swaps.size(); i++) {
            final int y = plateY + i * (boxH + gapV);
            drawBadge(g, cx, y, boxH, swaps.get(i), maxBadgeW, passed);
        }
    }

    /**
     * 换乘标：<b>量宽与绘制是同一份计算</b>（本方法自己算 {@code boxW}，再用<b>同一批字体</b>画，
     * 不存在「算出来一个宽、画出来另一个宽」把色块撑成长条的可能）。
     *
     * <ul>
     *   <li>线路号是<b>纯数字</b> → 大号数字 + 右侧「号线 / Line N」两行；</li>
     *   <li>否则（无编号，例如「单轨线 monorail line」）→ 中文短名 / 英文名两行居中，
     *       绝不把整串线路名（甚至 `<i>单轨线 monorail line</i>`）当成大号数字画；</li>
     *   <li>两种都受 {@code maxBadgeW}（= 0.22 × 图宽）硬约束：超了先按 10% 逐档缩字号，
     *       缩到底还超就按同一字体量出来截断加「…」，所以色块永远是短牌，不会是长条。</li>
     * </ul>
     *
     * @return 实际标宽（0 = 中文 / 英文都空，没画）
     */
    private static int drawBadge(final Graphics2D g, final int cx, final int y, final int boxH,
                                 final XiamenStripPainter.Interchange swap, final int maxBadgeW,
                                 final boolean passed) {
        final String number = digitsOnly(swap.number);
        final boolean digits = !number.isEmpty();
        String lead = digits ? number : shortLineName(swap.name);
        final String sub = digits ? "号线" : "";
        String sub2 = digits ? "Line " + number : (swap.en == null ? "" : swap.en.trim());
        if (lead.isEmpty() && sub2.isEmpty()) {
            return 0;
        }

        final int padX = Math.max(2, Math.round(boxH * 0.20f));
        final int gap = Math.max(1, Math.round(boxH * 0.10f));
        final float leadBase = boxH * (digits ? 0.74f : 0.40f);
        final float subBase = boxH * (digits ? 0.30f : 0.28f);
        final float sub2Base = boxH * (digits ? 0.24f : 0.28f);

        float scale = 1f;
        Font leadFont = null;
        Font subFont = null;
        Font sub2Font = null;
        int leadW = 0;
        int subW = 0;
        int sub2W = 0;
        int needW = 0;
        for (int attempt = 0; attempt <= 16; attempt++) {
            leadFont = XiamenStripPainter.font().deriveFont(Font.BOLD, Math.max(5f, leadBase * scale));
            subFont = XiamenStripPainter.font().deriveFont(Font.PLAIN, Math.max(4.5f, subBase * scale));
            sub2Font = XiamenStripPainter.font().deriveFont(Font.PLAIN, Math.max(4.5f, sub2Base * scale));
            leadW = lead.isEmpty() ? 0 : g.getFontMetrics(leadFont).stringWidth(lead);
            subW = sub.isEmpty() ? 0 : g.getFontMetrics(subFont).stringWidth(sub);
            sub2W = sub2.isEmpty() ? 0 : g.getFontMetrics(sub2Font).stringWidth(sub2);
            needW = digits
                    ? leadW + gap + Math.max(subW, sub2W) + padX * 2
                    : Math.max(leadW, sub2W) + padX * 2;
            if (needW <= maxBadgeW || attempt == 16) {
                break;
            }
            scale *= 0.90f;
        }
        // 缩到底仍超宽：用同一字体量「…」截断，宽度仍落在 maxBadgeW 内。
        if (needW > maxBadgeW) {
            final int room = Math.max(6, maxBadgeW - padX * 2);
            if (digits) {
                sub2 = fitToWidth(g, sub2Font, sub2, Math.max(6, room - leadW - gap));
                sub2W = g.getFontMetrics(sub2Font).stringWidth(sub2);
                needW = leadW + gap + Math.max(subW, sub2W) + padX * 2;
            } else if (leadW >= sub2W) {
                lead = fitToWidth(g, leadFont, lead, room);
                leadW = g.getFontMetrics(leadFont).stringWidth(lead);
                needW = Math.max(leadW, sub2W) + padX * 2;
            } else {
                sub2 = fitToWidth(g, sub2Font, sub2, room);
                sub2W = g.getFontMetrics(sub2Font).stringWidth(sub2);
                needW = Math.max(leadW, sub2W) + padX * 2;
            }
        }

        final int boxW = Math.min(maxBadgeW, Math.max(boxH, needW));
        final int x = cx - boxW / 2;
        final int rgb = passed ? PASSED_GRAY : swap.rgb;
        g.setColor(new Color((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF));
        g.fill(new RoundRectangle2D.Float(x, y, boxW, boxH,
                Math.min(boxW, boxH) * 0.30f, Math.min(boxW, boxH) * 0.30f));

        g.setColor(Color.WHITE);
        if (digits) {
            final FontMetrics lfm = g.getFontMetrics(leadFont);
            g.setFont(leadFont);
            g.drawString(lead, x + padX, y + (boxH + lfm.getAscent() - lfm.getDescent()) / 2f);
            final int textX = x + padX + leadW + gap;
            g.setFont(subFont);
            final FontMetrics sfm = g.getFontMetrics(subFont);
            g.drawString(sub, textX, y + boxH * 0.34f + (sfm.getAscent() - sfm.getDescent()) / 2f);
            g.setFont(sub2Font);
            final FontMetrics s2fm = g.getFontMetrics(sub2Font);
            g.drawString(sub2, textX, y + boxH * 0.74f + (s2fm.getAscent() - s2fm.getDescent()) / 2f);
        } else {
            final boolean twoLines = !lead.isEmpty() && !sub2.isEmpty();
            if (!lead.isEmpty()) {
                drawCenteredLine(g, leadFont, lead, cx, y + boxH * (twoLines ? 0.34f : 0.5f));
            }
            if (!sub2.isEmpty()) {
                drawCenteredLine(g, sub2Font, sub2, cx,
                        y + boxH * (lead.isEmpty() ? 0.5f : 0.74f));
            }
        }
        return boxW;
    }

    /** 单行文字：在 {@code (cx, cy)} 水平居中、按行中心垂直居中。 */
    private static void drawCenteredLine(final Graphics2D g, final Font font, final String text,
                                         final int cx, final float cy) {
        g.setFont(font);
        final FontMetrics fm = g.getFontMetrics(font);
        final int tw = fm.stringWidth(text);
        g.drawString(text, cx - tw / 2f, cy + (fm.getAscent() - fm.getDescent()) / 2f);
    }

    /** 只有纯数字才算线路号；空串 / {@code K3} / 整串线路名一律返回空串（走无编号两行版式）。 */
    private static String digitsOnly(final String raw) {
        final String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) {
            return "";
        }
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c < '0' || c > '9') {
                return "";
            }
        }
        return text;
    }

    /**
     * 换乘标数据只打一条日志（每个 JVM 一次）：实机核查用，输出该站每个换乘的
     * {@code number / name / en} <b>原值</b>与当帧标宽上限。
     */
    private static void logBadgesOnce(final java.util.List<XiamenStripPainter.Interchange> swaps,
                                      final int imageWidth) {
        if (swaps == null || !BADGE_LOGGED.compareAndSet(false, true)) {
            return;
        }
        final StringBuilder sb = new StringBuilder("[lte][sz-badge] imgW=").append(imageWidth)
                .append(" cap=").append(Math.round(imageWidth * NO_NUM_MAX_W_RATIO));
        for (final XiamenStripPainter.Interchange s : swaps) {
            sb.append(" | idx=").append(s.stationIndex)
                    .append(" number=[").append(s.number == null ? "null" : s.number)
                    .append("] name=[").append(s.name == null ? "null" : s.name)
                    .append("] en=[").append(s.en == null ? "null" : s.en).append(']');
        }
        System.out.println(sb);
    }

    /** 换乘线路中文短名：「单轨线」→「单轨」；去掉 号线 / 线 / Line N 这类后缀（剥空就保留原名）。 */
    private static String shortLineName(final String raw) {
        final String original = raw == null ? "" : raw.trim();
        // 中英同串（单轨线 monorail line）先只取中文段，免得多出来的英文把标拉长。
        String name = XiamenStripPainter.splitBilingual(original)[0].trim();
        if (name.isEmpty()) {
            name = original;
        }
        name = name.replaceAll("(?i)\\s*line\\s*\\d*$", "").trim();
        if (name.endsWith("号线")) {
            name = name.substring(0, name.length() - 2).trim();
        } else if (name.endsWith("线")) {
            name = name.substring(0, name.length() - 1).trim();
        }
        return name.isEmpty() ? original : name;
    }

    /** 把文字缩到给定宽度内（极端兜底）：超出就裁字加「…」。 */
    private static String fitToWidth(final Graphics2D g, final Font font, final String text,
                                     final int maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 4) {
            return text == null ? "" : text;
        }
        String cut = text;
        while (cut.length() > 1
                && g.getFontMetrics(font).stringWidth(cut + "…") > maxWidth) {
            cut = cut.substring(0, cut.length() - 1);
        }
        return cut.length() < text.length() ? cut + "…" : text;
    }

    private static void drawNames(final Graphics2D g, final int[] xs, final String[] cjk,
                                  final String[] en, final int baselineY, final int height, final int currentIndex,
                                  final boolean showPassed) {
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
            // 已过站整站变灰（仅方向 1 / 2）；当前站（中英）变红
            final boolean passed = showPassed && i < currentIndex;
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
                g.drawString(enText, xs[i] - enW, baselineY + Math.round(cjkSize * 0.70f));
            }
            g.setTransform(old);
        }
    }

    /**
     * 终点箭头：粗箭杆 + 粗 V 形 chevron（形状统一走 {@link ChevronArrow}，与方向段 / 门上面板一致）。
     *
     * @param baseX 线路带终点 = V 的<b>内凹口</b>（线路带画到这里，不是画到箭尖，接缝无白线）
     * @param tipX  箭尖 x（MITER 尖角正好落在这里，顶着端点圆）
     */
    private static void drawChevron(final Graphics2D g, final Color color, final float baseX,
                                    final int tipX, final int lineY, final float thickness,
                                    final float span, final boolean rightward) {
        ChevronArrow.paint(g, color, baseX, tipX, lineY, thickness, span, rightward);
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

        // 4 个方向档位各出一张，供离线目检（0 无 / 1 左 / 2 右 / 3 两端）
        for (int d = 0; d <= 3; d++) {
            final BufferedImage variant = paint(cjk, en, 5, 0x0DA64A, swaps, d, 5.2f);
            javax.imageio.ImageIO.write(variant, "png", new java.io.File(dir, "sz-route-map-d" + d + ".png"));
        }

        // 无编号换乘标：「单轨线 / Monorail」（有英文 = 中英两行）、「机场线」（无英文 = 只画中文），
        // 宽度都受 0.22×图宽 限制，不再拉成长条。
        final XiamenStripPainter.Interchange[] noNumber = new XiamenStripPainter.Interchange[] {
                new XiamenStripPainter.Interchange(2, 0x00A551, "", "单轨线", "Monorail"),
                new XiamenStripPainter.Interchange(5, 0x8E2B32, "11", "11号线"),
                new XiamenStripPainter.Interchange(5, 0x00A551, "", "单轨线", "Monorail"),
                new XiamenStripPainter.Interchange(6, 0x2F6FB2, "", "机场线", ""),
        };
        final BufferedImage noNumMap = paint(cjk, en, 5, 0x0DA64A, noNumber, 2, 5.2f);
        javax.imageio.ImageIO.write(noNumMap, "png", new java.io.File(dir, "sz-route-map-nonumber.png"));

        // 实拍形态：线路名中英同串（`单轨线 monorail line`，**没有** || 分隔符）——
        // 上一版就是这一形态漏了：name 整串进中文行、en 空，画成一条长色块。
        final XiamenStripPainter.Interchange[] realRaw = new XiamenStripPainter.Interchange[] {
                XiamenStripPainter.Interchange.ofLine(2, 0x00A551, "", "单轨线 monorail line"),
                XiamenStripPainter.Interchange.ofLine(5, 0x8E2B32, "11", "11号线||Line 11"),
                XiamenStripPainter.Interchange.ofLine(5, 0x00A551, "", "单轨线 monorail line"),
                XiamenStripPainter.Interchange.ofLine(6, 0x2F6FB2, "", "机场线 Airport Line"),
        };
        final BufferedImage realMap = paint(cjk, en, 5, 0x0DA64A, realRaw, 2, 5.2f);
        javax.imageio.ImageIO.write(realMap, "png", new java.io.File(dir, "sz-route-map-nonumber-real.png"));
        for (final XiamenStripPainter.Interchange s : realRaw) {
            System.out.println("[preview] raw->number=[" + s.number + "] name=[" + s.name
                    + "] en=[" + s.en + "]");
        }

        final BufferedImage panel = ShenzhenDirectionPanel.paint("老街", "Laojie",
                "国贸", "Guomao", "大剧院", "Grand Theater", 0x0DA64A, 0, 4.6f);
        javax.imageio.ImageIO.write(panel, "png", new java.io.File(dir, "sz-door-panel.png"));
        System.out.println("wrote previews to " + dir.getAbsolutePath());
    }
}
