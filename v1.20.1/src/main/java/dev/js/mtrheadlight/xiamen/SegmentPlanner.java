// 「这一块面板画什么」的分段函数：纯计算、无状态、不引用任何 MC / MTR 类型。
//
// 为什么需要它：MTR 自己的吊板只有固定的几档显示（刷子右键改 ARROW_DIRECTION、
// 剪刀改 PERSISTENT），并没有“线路图 / 站名 / 往XX方向”自动循环。我们要的是
// **按方块位置自动循环**，所以把“位置 → 段”的规则抽成这一个类，厦门和深圳共用：
// 厦门拿到的段去映射 MTR 的 RenderType（让 MTR 画），深圳拿到的段决定用哪个画家。
//
// 两个品牌、两种方块，同一份公式：
//   · 半高玻璃：12 格三循环，两条轴同时取模（x + z）
//         floorMod(x + z, 12) ∈ [0,4) → ROUTE / [4,8) → STATION / [8,12) → DIRECTION
//   · 全高吊板：门洞正上方固定 STATION（不参与循环）；其余 8 格二循环
//         floorMod(沿站台方向的那条坐标, 8) ∈ [0,4) → ROUTE，否则 DIRECTION
//
// 为什么用“整段”的坐标而不是每一格：MTR 的贴图宽度是「连续同类型方块」的整段
// （RenderRouteBase#getTextureNumber 沿站台走，遇到 SIDE_EXTENDED 边界才停），
// 一个 4 格宽的段共用一张图、铺满 4 格 —— 不会每格一换。
package dev.js.mtrheadlight.xiamen;

/** 面板分段：线路图 / 站名 / 往 XX 方向。 */
public final class SegmentPlanner {

    /** 玻璃的循环长度（格）。 */
    public static final int GLASS_CYCLE = 8;

    /** 吊板的循环长度（格）：三档 × 4 格。 */
    public static final int TOP_CYCLE = 12;

    /** 一档占几格。 */
    public static final int SEGMENT_LENGTH = 4;

    /** 这一块面板画什么。 */
    public enum Segment {
        /** 线路图。 */
        ROUTE,
        /** 站名面板（本站 / 上一站 / 下一站）。 */
        STATION,
        /** 往 XX 方向。 */
        DIRECTION
    }

    private SegmentPlanner() {
    }

    /**
     * 半高 APG 玻璃的 12 格三循环 —— 与吊板共用「站台沿线位置」这一套坐标
     * （两轴同时取模：{@code floorMod(x + z, 12)}），三种内容各占 4 格。
     *
     * <p>注意这里<b>不是</b> MTR 的 8 格二循环：MTR 的 {@code RenderAPGGlass} 只有
     * 线路图 / 箭头两档，站名靠 {@code renderAdditional} 那行小字；我们要的是和吊板一致的
     * 三档循环（线路图 / 站名 / 往XX方向），所以由 {@link SegmentPlanner} 统一决定。</p>
     */
    public static Segment forGlass(final int x, final int z) {
        final int slot = Math.floorMod(x + z, TOP_CYCLE);
        if (slot < SEGMENT_LENGTH) {
            return Segment.ROUTE;
        }
        if (slot < SEGMENT_LENGTH * 2) {
            return Segment.STATION;
        }
        return Segment.DIRECTION;
    }

    /**
     * 全高吊板的 12 格三循环：{@code floorMod(coord, 12)} → ROUTE / STATION / DIRECTION。
     *
     * @param runAlongX {@code true} = 面板沿 x 轴排（面朝南北），取 {@code x}；
     *                  {@code false} = 面板沿 z 轴排（面朝东西），取 {@code z}
     */
    public static Segment forTop(final int x, final int z, final boolean runAlongX,
                                final boolean belowIsDoor) {
        // 站名跟着门走：门洞正上方的吊板固定画站名面板
        if (belowIsDoor) {
            return Segment.STATION;
        }
        // 其余位置：线路图 / 往XX方向 两选一循环
        return Math.floorMod(runAlongX ? x : z, GLASS_CYCLE) < SEGMENT_LENGTH
                ? Segment.ROUTE
                : Segment.DIRECTION;
    }

}