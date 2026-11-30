// 统一的「粗箭杆 + 粗 V 形 chevron」箭头（纯 AWT，可离线预览）。
//
// 用户实机反馈：色带和箭头之间断开 —— 旧版每个位置各画各的（实心三角 / 细 V / 直角箭头），
// 带子要么停在箭尖、要么停在箭根外侧，接缝处留一条白缝。现在全部改成同一个形状：
//
//        ┌────────────┐╲
//        │   箭杆      ╲    ← 箭杆右端越过 V 的内凹口 0.15×杆粗，压在两条臂交汇的实心区里
//        └──────────────╲      （带子和箭头连成一片，抗锯齿也不会在凹口处留下白线）
//                        ╲
//   箭杆粗细 = 臂粗 = t；两条臂 45°（张角 90°）；臂端方头（CAP_BUTT）、尖角 MITER。
//
// 几何（右行为例，t = 臂粗/杆粗，span = 臂中线到中轴的垂直距离）：
//   · 顶点 vertexX  = tipX  - t/√2      （描边的 MITER 尖角正好落在 tipX）
//   · 内凹口 notchX = tipX  - √2·t      （箭杆/色带必须画到这里，不能停在 tipX）
//   · 臂后端 backX  = vertexX - span
//   · 整支箭头外接盒 ≈ (span + t/√2) × (2·span + √2·t)
// 这支形状被 5 个绘制位置共用（深圳/厦门方向段、深圳线路图、门上面板、厦门线路条），只按各自的
// “带子粗细”换算尺寸，所以五处的箭头长得一样。
package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

/** 粗箭杆 + 粗 V 形 chevron。 */
final class ChevronArrow {

    /** 1/√2 —— 45° 臂的轴向投影 / 描边尖角外伸量。 */
    static final float INV_SQRT2 = 0.70710677f;

    /** 臂中线半高 ÷ 臂粗：加上方头外沿后箭头垂直总高 = 3.54×臂粗（= 0.46h，臂粗 0.13h 时）。 */
    static final float SPAN_RATIO = 1.415f;

    private ChevronArrow() {
    }

    /** 内凹口离箭尖的距离 ÷ 臂粗：色带/箭杆要画到这里才接得上。 */
    static float notchInset(final float thickness) {
        return thickness * 2f * INV_SQRT2;
    }

    /** 箭尖到臂后端的最外沿的水平距离 ÷ 臂粗（= 整支箭头的宽度）。 */
    static float width(final float thickness) {
        return thickness * (SPAN_RATIO + INV_SQRT2);
    }

    /**
     * 与色带直连的箭头（线路图两端 / 门上面板右端）：<b>臂粗 = 杆粗 = 色带粗细 t</b>。
     *
     * <p>色带由调用方画到 V 的内凹口（{@link #notchInset(float)} 给出的位置），这里只补 V 和凹口里
     * 那一小截同色填充 —— 接缝是一条直线，不会出现“带子比箭头粗”的台阶。</p>
     *
     * @param tailX     色带终点（= V 的内凹口；从这里往箭尖方向补 0.15×t 的同色填充）
     * @param tipX      箭尖 x
     * @param cy        中轴 y
     * @param lineWidth 色带粗细 t（= 臂粗 = 杆粗）
     * @param spanRatio 臂中线半高 ÷ t（决定箭头张开多大；线路图 1.7、门面板 2.0）
     * @param rightward 朝右
     */
    static void paintRibbon(final Graphics2D g, final Color color, final float tailX, final float tipX,
                            final float cy, final float lineWidth, final float spanRatio,
                            final boolean rightward) {
        paint(g, color, tailX, tipX, cy, lineWidth, lineWidth * spanRatio, rightward);
    }

    /**
     * 独立箭头（方向段：深圳 / 厦门）：<b>细杆 + 45° 方头 V</b>，尺寸全部由整支箭头的总高 H 换算。
     *
     * <p>垂直总高正好 = H（两条臂的方头外沿算在内）；杆粗 / 臂粗 = {@code thickRatio × H}；
     * 水平长度 = {@code lenRatio × H}（杆从尾端一直填到 V 的内凹口）。按实拍：H ≈ 文字高度、
     * 杆粗 ≈ 0.16H、长 ≈ 1.10H —— 一支又细又长的箭头，不是“往XX”旁边的一团黑。</p>
     *
     * @param tipX       箭尖 x
     * @param cy         中轴 y（调用方传文字块中线）
     * @param height     箭头垂直总高 H
     * @param thickRatio 杆粗 ÷ H
     * @param lenRatio   水平长度 ÷ H
     * @param rightward  朝右
     */
    static void paintStandalone(final Graphics2D g, final Color color, final float tipX,
                                final float cy, final float height,
                                final float thickRatio, final float lenRatio,
                                final boolean rightward) {
        final float t = height * thickRatio;
        // 方头外沿再各外扩 (t/2)·cos45°，扣掉它们，垂直总高才是 H。
        final float span = Math.max(t * 0.4f, (height - t * INV_SQRT2) / 2f);
        final float sign = rightward ? 1f : -1f;
        final float tailX = tipX - sign * height * lenRatio;
        paint(g, color, tailX, tipX, cy, t, span, rightward);
    }

    /**
     * 画一整支箭头：V + 箭杆。
     *
     * @param tailX     箭杆尾端 x（远离箭尖那一侧；可以就是色带终点）
     * @param tipX      箭尖 x（MITER 尖角正好落在这里）
     * @param cy        中轴 y
     * @param thickness 箭杆 / 臂粗 t
     * @param span      臂中线半高（{@link #SPAN_RATIO} × t 为照片比例）
     * @param rightward 箭头朝右（false = 朝左，整支镜像）
     */
    static void paint(final Graphics2D g, final Color color, final float tailX, final float tipX,
                      final float cy, final float thickness, final float span,
                      final boolean rightward) {
        final float sign = rightward ? 1f : -1f;
        final float vertexX = tipX - sign * thickness * INV_SQRT2;
        final float notchX = vertexX - sign * thickness * INV_SQRT2;
        final float backX = vertexX - sign * span;

        g.setColor(color);
        g.setStroke(new BasicStroke(thickness, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        final Path2D.Float v = new Path2D.Float();
        v.moveTo(backX, cy - span);
        v.lineTo(vertexX, cy);
        v.lineTo(backX, cy + span);
        g.draw(v);

        // 箭杆：矩形一直填到内凹口里 0.15×杆粗（不是停在箭尖）。这一段正好压在两条臂交汇的
        // 实心区里 —— 杆、凹口、两条臂连成一片，接缝处不会有白线，也不会在凹口里戳出方角。
        final float half = thickness / 2f;
        final float shaftEnd = notchX + sign * thickness * 0.15f;
        final float x0 = Math.min(tailX, shaftEnd);
        final float w = Math.abs(shaftEnd - tailX);
        if (w > 0.5f) {
            g.fill(new Rectangle2D.Float(x0, cy - half, w, thickness));
        }
    }
}
