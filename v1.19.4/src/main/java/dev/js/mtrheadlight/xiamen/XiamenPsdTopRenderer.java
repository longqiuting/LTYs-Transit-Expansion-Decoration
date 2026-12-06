// 吊板渲染器：MTR 的 RenderPSDTop 子类；“哪一段画什么”由 SegmentPlanner 按方块位置决定。
//
// 分段规则与 1.20.1 基线完全一致（SegmentPlanner.forTop）：
//   门洞正上方 → 站名（固定，不参与循环）；
//   其余位置   → floorMod(沿站台的那条坐标, 8)：0..3 线路图 / 4..7 往 XX 方向。
//
// 与 1.20.1 的差别只有“谁来画”：
//   · 1.20.1 的 MTR 3.6.4.2 有 RenderType.STATION_NAME，站名段直接交回 MTR；
//   · 旧版 MTR 3.2.2 的 RenderRouteBase.RenderType 只有 ARROW / ROUTE / NONE（javap 核对过），
//     没有 STATION_NAME，所以三档内容仍由本模组自绘：
//       站名段 → XiamenPanelCache.stationPlate(transparent=true)：自绘「透明底 + 黑字」两行站名
//                （与 1.20.1 的 RouteMapGenerator#generateStationName 同观感；3.2.2 的白底单行图
//                贴在吊板上就是一块大白板，不再使用）；
//       线路图 → XiamenPanelCache.topPanel（XiamenRouteStrip，和 1.20.1 的 ROUTE 位图同源）；
//       方向段 → XiamenDirectionArrow（缓存键带 xm，和深圳那张分开，不与 1.20.1 基线打架）。
//
// 深圳（方块品牌 shenzhen）走 ShenzhenRouteCache 的独立贴图，getRenderType 返回 NONE。
package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.BlockPSDAPGGlassEndBase;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import mtr.client.IDrawing;
import mtr.render.RenderPSDTop;
import mtr.render.RenderRouteBase;
import mtr.render.RenderTrains;
import mtr.render.StoredMatrixTransformations;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

/**
 * 吊板（全高 PSD 的 {@code y+2}）渲染器。
 *
 * <p>分段（两个品牌共用 {@link SegmentPlanner}，按方块位置算、不加任何新属性）：
 * 门洞正上方 → 站名（固定，不参与循环）；其余位置 → {@code floorMod(沿站台的那条坐标, 8)}
 * 二选一：0..3 线路图 / 4..7 往 XX 方向。</p>
 *
 * <p><b>深圳</b>（方块品牌 {@code shenzhen}）走 {@code ShenzhenRouteCache} 的独立贴图：
 * {@code getRenderType} 返回 {@link mtr.render.RenderRouteBase.RenderType#NONE}，
 * 三种段各取一张自己生成的图 scheduleRender —— 一次都不请求 MTR 的 route map，
 * 所以同一站台上厦门门和深圳门不会互相顶掉缓存。</p>
 */
public class XiamenPsdTopRenderer extends RenderPSDTop {

    /** 这一格吊板属于哪一段：{@code getRenderType} 记下、{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SEGMENT = new ThreadLocal<>();

    /** 深圳吊板的分段：与 SEGMENT 分开存（深圳走自己的贴图缓存，不 push 厦门作用域）。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal<>();

    public XiamenPsdTopRenderer(final BlockEntityRenderDispatcher dispatcher) {
        super(dispatcher);
    }

    /** 这一块吊板是不是深圳版本（由方块实例上的线路品牌决定，白名单式，不做字符串猜测）。 */
    private static boolean isShenzhen(final BlockState state) {
        return state != null && "shenzhen".equals(XiamenObjects.lineOf(state.getBlock()).brand);
    }

    /**
     * 这一块吊板属于哪一段；{@code null} = 不画（MTR 对「端部玻璃上方的吊板」就是留空）。
     *
     * <p>{@code pos} 是 MTR 传进来的<b>整段最左/最前那一格</b>，所以一次判定就是整段的面板
     * —— 和 MTR 的贴图宽度（整段共一张）对齐。
     */
    private static SegmentPlanner.Segment segmentOf(final BlockView world, final BlockPos pos,
                                                    final BlockState state) {
        // MTR 的几何规则（与品牌无关）：不固定的吊板压在端部玻璃上时不画面板。
        final BlockPSDTop.EnumPersistent persistent =
                IBlock.getStatePropertySafe(state, BlockPSDTop.PERSISTENT);
        if (persistent == BlockPSDTop.EnumPersistent.NONE
                && world.getBlockState(pos.down()).getBlock() instanceof BlockPSDAPGGlassEndBase) {
            return null;
        }
        // 面板沿哪条轴排：面朝南北（z 轴）→ 整排沿 x；面朝东西（x 轴）→ 整排沿 z。
        final Direction facing = IBlock.getStatePropertySafe(state, Properties.HORIZONTAL_FACING);
        final boolean runAlongX = facing.getAxis() == Direction.Axis.Z;
        return SegmentPlanner.forTop(pos.getX(), pos.getZ(), runAlongX, isAboveDoor(world, pos));
    }

    /**
     * 这块吊板是不是压在门洞上：<b>向下 1~3 格内只要有一格是屏蔽门（任意半格 / 任意线路）就算门洞</b>。
     * 一旦遇到「不属于屏蔽门族」的方块（空气以外的普通方块、地面）就停 —— 免得穿楼层误判。
     */
    private static boolean isAboveDoor(final BlockView world, final BlockPos pos) {
        BlockPos cursor = pos;
        for (int i = 0; i < 3; i++) {
            cursor = cursor.down();
            final BlockState below = world.getBlockState(cursor);
            final net.minecraft.block.Block block = below.getBlock();
            if (block instanceof mtr.block.BlockPSDAPGDoorBase) {
                return true;
            }
            // 玻璃 / 端部 / 空气：继续往下找门；其他方块到此为止。
            if (!(block instanceof mtr.block.BlockPSDAPGBase) && !below.isAir()) {
                return false;
            }
        }
        return false;
    }

    @Override
    protected RenderRouteBase.RenderType getRenderType(final BlockView world, final BlockPos pos,
                                                       final BlockState state) {
        // ★ 深圳：直接 NONE —— MTR 的 getRouteMap / getDirectionArrow 一次都不会被调用。
        if (isShenzhen(state)) {
            SEGMENT.remove();
            SZ_SEGMENT.set(segmentOf(world, pos, state));
            return RenderRouteBase.RenderType.NONE;
        }
        // 厦门：三档内容都由本模组自绘（旧版 MTR 3.2.2 没有 STATION_NAME），MTR 只负责下沿色带。
        SZ_SEGMENT.remove();
        SEGMENT.set(segmentOf(world, pos, state));
        XiamenRouteScope.push(true);
        XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
        XiamenRouteScope.kind("top");
        XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
        return RenderRouteBase.RenderType.NONE;
    }

    @Override
    protected void renderAdditional(final StoredMatrixTransformations storedMatrixTransformations,
                                    final long platformId, final BlockState state,
                                    final int leftBlocks, final int rightBlocks,
                                    final Direction facing, final int color, final int light) {
        if (isShenzhen(state)) {
            // 深圳走自己的贴图；没有 push 过作用域，所以这里也不 pop。
            final SegmentPlanner.Segment szSegment = SZ_SEGMENT.get();
            SZ_SEGMENT.remove();
            renderShenzhenPanel(storedMatrixTransformations, platformId, state, szSegment,
                    leftBlocks, rightBlocks, facing, color, light);
            return;
        }
        try {
            final SegmentPlanner.Segment segment = SEGMENT.get();
            if (segment != null) {
                drawPanel(storedMatrixTransformations, platformId, state, segment,
                        leftBlocks, rightBlocks, facing, color, light);
            }
            // 面板下沿那条 1px 色带仍旧交给 MTR（RenderPSDTop#renderAdditional 只画色带）。
            super.renderAdditional(storedMatrixTransformations, platformId, state,
                    leftBlocks, rightBlocks, facing, color, light);
        } finally {
            SEGMENT.remove();
            XiamenRouteScope.pop();
        }
    }

    /**
     * 深圳吊板：线路图 / 门上方车站面板 / 往 XX 方向三种段各取一张
     * {@link dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache} 的贴图，按 MTR 的 route map
     * 同一套几何（leftBlocks / rightBlocks / sidePadding / padding）铺满整段面板。
     *
     * <p>透明底（{@code transparent = true}）：吊板本体由方块模型画，面板只叠文字 / 线路带。</p>
     */
    private void renderShenzhenPanel(final StoredMatrixTransformations stored, final long platformId,
                                     final BlockState state, final SegmentPlanner.Segment segment,
                                     final int leftBlocks, final int rightBlocks,
                                     final Direction facing, final int color, final int light) {
        // MTR 对 SIDE_EXTENDED == SINGLE 的方块不画任何贴图面板 —— 保持一致。
        if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
            return;
        }
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (segment == null || !(width > 0.0f) || !(height > 0.0f)) {
            // 面板不画，但下沿的色带照旧（MTR 在任何吊板上都画它）。
            super.renderAdditional(stored, platformId, state, leftBlocks, rightBlocks, facing, color, light);
            return;
        }
        final float aspect = width / height;
        final int arrowDirection = XiamenRouteScope.arrowOf(state);

        final Identifier texture;
        switch (segment) {
            case ROUTE:
                texture = ShenzhenRouteCache.routeMap(platformId, arrowDirection, aspect, true);
                break;
            case DIRECTION:
                texture = ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, true);
                break;
            case STATION:
            default:
                texture = ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, true);
                break;
        }
        if (texture != null) {
            RenderTrains.scheduleRender(texture, false, RenderTrains.QueuedRenderLayer.EXTERIOR,
                    (matrices, vertexConsumer) -> {
                        stored.transform(matrices);
                        IDrawing.drawTexture(matrices, vertexConsumer,
                                leftBlocks == 0 ? this.sidePadding : 0.0f, this.topPadding, 0.0f,
                                1.0f - (rightBlocks == 0 ? this.sidePadding : 0.0f),
                                1.0f - this.bottomPadding, 0.0f,
                                ((float) leftBlocks - (leftBlocks == 0 ? 0.0f : this.sidePadding)) / width, 0.0f,
                                (width - (float) rightBlocks
                                        + (rightBlocks == 0 ? 0.0f : this.sidePadding)) / width,
                                1.0f,
                                facing, color, light);
                        matrices.pop();
                    });
        }
        // 面板下沿那条 1px 色带仍旧交给 MTR（RenderPSDTop#renderAdditional 只画色带，不碰线路图）。
        super.renderAdditional(stored, platformId, state, leftBlocks, rightBlocks, facing, color, light);
    }

    /**
     * 厦门吊板：按 {@link SegmentPlanner} 选的段取一张贴图，按 MTR 的 route map 同一套几何铺满面板。
     * <ul>
     *   <li><b>STATION</b>：{@link XiamenPanelCache#stationPlate}（自绘，透明底 + 黑字两行站名）；</li>
     *   <li><b>DIRECTION</b>：{@link dev.js.mtrheadlight.xiamen.XiamenDirectionArrow}（xm 缓存键）；</li>
     *   <li><b>ROUTE</b>：{@link XiamenPanelCache#topPanel}（与 1.20.1 的 ROUTE 位图同源）。</li>
     * </ul>
     */
    private void drawPanel(final StoredMatrixTransformations stored, final long platformId,
                           final BlockState state, final SegmentPlanner.Segment segment,
                           final int leftBlocks, final int rightBlocks,
                           final Direction facing, final int color, final int light) {
        // MTR 对 SIDE_EXTENDED == SINGLE 的方块不画任何贴图面板 —— 保持一致。
        if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
            return;
        }
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (!(width > 0.0f) || !(height > 0.0f)) {
            return;
        }
        final float aspect = width / height;
        final int arrowDirection = XiamenRouteScope.arrowOf(state);

        Identifier texture;
        switch (segment) {
            case STATION:
                texture = XiamenPanelCache.stationPlate(platformId, aspect, true);
                break;
            case DIRECTION:
                texture = ShenzhenRouteCache.xiamenDirectionArrow(platformId, arrowDirection, aspect, true);
                break;
            case ROUTE:
            default:
                texture = XiamenPanelCache.topPanel(platformId, arrowDirection, aspect);
                if (texture == null) {
                    // 数据没到 / 画不出来：退回 MTR 自己的线路图。
                    texture = XiamenPanelCache.mtrRouteMap(platformId, (arrowDirection & 0x3) == 2, aspect, true);
                }
                break;
        }
        if (texture == null) {
            return;
        }
        final Identifier finalTexture = texture;
        RenderTrains.scheduleRender(finalTexture, false, RenderTrains.QueuedRenderLayer.EXTERIOR,
                (matrices, vertexConsumer) -> {
                    stored.transform(matrices);
                    IDrawing.drawTexture(matrices, vertexConsumer,
                            leftBlocks == 0 ? this.sidePadding : 0.0f, this.topPadding, 0.0f,
                            1.0f - (rightBlocks == 0 ? this.sidePadding : 0.0f),
                            1.0f - this.bottomPadding, 0.0f,
                            ((float) leftBlocks - (leftBlocks == 0 ? 0.0f : this.sidePadding)) / width, 0.0f,
                            (width - (float) rightBlocks
                                    + (rightBlocks == 0 ? 0.0f : this.sidePadding)) / width,
                            1.0f,
                            facing, color, light);
                    matrices.pop();
                });
    }
}
