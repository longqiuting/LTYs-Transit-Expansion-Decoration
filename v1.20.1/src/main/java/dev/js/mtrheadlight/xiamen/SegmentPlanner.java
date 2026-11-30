// 「这一块面板画什么」的分段函数：纯计算、无状态、不引用任何 MC / MTR 类型。
//
// 为什么需要它：MTR 自己的吊板只有固定的几档显示（刷子右键改 ARROW_DIRECTION、
// 剪刀改 PERSISTENT），并没有“线路图 / 站名 / 往XX方向”自动循环。我们要的是
// **按方块位置自动循环**，所以把“位置 → 段”的规则抽成这一个类，厦门和深圳共用：
// 厦门拿到的段去映射 MTR 的 RenderType（让 MTR 画），深圳拿到的段决定用哪个画家。
//
// 两个品牌、两种方块，同一份公式：
//   · 半高玻璃：8 格循环（与 MTR RenderAPGGlass#getRenderType 同一条公式）
//         floorMod(x, 8) < 4 == floorMod(z, 8) < 4  →  DIRECTION，否则 ROUTE
//   · 全高吊板：12 格三循环，沿站台方向取坐标
//         floorMod(coord, 12) ∈ [0,4) → ROUTE
//                             ∈ [4,8) → STATION（站名面板）
//                             ∈ [8,12) → DIRECTION（往XX方向）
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
     * 半高 APG 玻璃的 8 格循环 —— 与 MTR 的公式逐字一致：
     * {@code Math.floorMod(x, 8) < 4 == Math.floorMod(z, 8) < 4 ? ARROW : ROUTE}。
     *
     * <p>MTR 这里不用“沿站台的那条轴”，因为它对两个轴同时取模；照抄即可，
     * 这样深圳玻璃和 MTR 玻璃的交替位置完全对得上。</p>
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