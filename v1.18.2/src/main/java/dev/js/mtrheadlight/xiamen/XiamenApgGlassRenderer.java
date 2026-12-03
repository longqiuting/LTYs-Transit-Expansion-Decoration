// 半高 APG 玻璃渲染器：MTR 的 RenderAPGGlass 子类；“哪一段画什么”由 SegmentPlanner 决定。
//
// 1.19.4 首批：只保留厦门线路。线路图 / 站名 / 往 XX 方向三档全部自绘：
//   · 线路图 → XiamenRouteStrip（透明/白底由本类决定）；
//   · 站名   → MTR 的 getSingleRowStationName（白底黑字，不反着画在另一侧）；
//   · 方向   → XiamenDirectionPanel（当前站名，不画小箭头）。
// 内容只落在**上半格**：下半格不画，避免整块面板被拉长一倍。
package dev.js.mtrheadlight.xiamen;

import mtr.block.IBlock;
import mtr.client.IDrawing;
import mtr.render.RenderAPGGlass;
import mtr.render.RenderRouteBase;
import mtr.render.RenderTrains;
import mtr.render.StoredMatrixTransformations;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

/**
 * 半高 APG 玻璃的渲染器。
 *
 * <p>玻璃的分段是 12 格三循环（{@link SegmentPlanner#forGlass}）：0..3 线路图 / 4..7 站名 /
 * 8..11 往 XX 方向。整段共用一张图，所以 {@code pos} 取 MTR 传进来的「整段最左/最前一格」。
 */
public class XiamenApgGlassRenderer extends RenderAPGGlass {

    /** 这一格玻璃属于哪一段：{@code getRenderType} 记下、{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SEGMENT = new ThreadLocal<>();

    public XiamenApgGlassRenderer(final BlockEntityRenderDispatcher dispatcher) {
        super(dispatcher);
    }

    /** 内容画在<b>上半格</b>：APG 玻璃两格高，MTR 的线路图 / 色带 / 站名全部以上半格为原点。 */
    private static boolean isContentHalf(final BlockState state) {
        return IBlock.getStatePropertySafe(state, HALF) == DoubleBlockHalf.UPPER;
    }

    @Override
    protected RenderRouteBase.RenderType getRenderType(final BlockView world, final BlockPos pos,
                                                       final BlockState state) {
        final SegmentPlanner.Segment segment = SegmentPlanner.forGlass(pos.getX(), pos.getZ());
        SEGMENT.set(isContentHalf(state) ? segment : null);
        XiamenRouteScope.push(true);
        XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
        XiamenRouteScope.kind("glass");
        XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
        return RenderRouteBase.RenderType.NONE;
    }

    @Override
    protected void renderAdditional(final StoredMatrixTransformations storedMatrixTransformations,
                                    final long platformId, final BlockState state,
                                    final int leftBlocks, final int rightBlocks,
                                    final Direction facing, final int color, final int light) {
        try {
            final SegmentPlanner.Segment segment = SEGMENT.get();
            if (segment == null) {
                // 下半格：不画内容，也不画色带（与 MTR 的「只画上段」一致）。
                return;
            }
            // 单格不画面板（MTR 的规则）。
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
                    texture = XiamenPanelCache.stationName(platformId, aspect);
                    break;
                case DIRECTION:
                    texture = XiamenPanelCache.directionPanel(platformId, arrowDirection, aspect);
                    break;
                case ROUTE:
                default:
                    texture = XiamenPanelCache.glassPanel(platformId, arrowDirection, aspect);
                    break;
            }
            if (texture == null) {
                texture = XiamenPanelCache.mtrRouteMap(platformId, arrowDirection == 2, aspect, false);
            }
            if (texture != null) {
                drawPanel(storedMatrixTransformations, texture, leftBlocks, rightBlocks,
                        facing, color, light, width);
            }
            renderColorStrip(storedMatrixTransformations, platformId, state, facing, color, light);
        } finally {
            SEGMENT.remove();
            XiamenRouteScope.pop();
        }
    }

    /** 把一张面板贴图铺在 MTR 原本放 route map 的那块面上（z = 0）。 */
    private void drawPanel(final StoredMatrixTransformations stored, final Identifier texture,
                           final int leftBlocks, final int rightBlocks, final Direction facing,
                           final int color, final int light, final float width) {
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

    /** MTR 的 APG 玻璃色带（0.75 ~ 0.78125，正面 + 背面两层）。 */
    private void renderColorStrip(final StoredMatrixTransformations stored, final long platformId,
                                  final BlockState state, final Direction facing,
                                  final int color, final int light) {
        try {
            final boolean isLeft = isLeft(state);
            final boolean isRight = isRight(state);
            final Identifier strip = mtr.client.ClientData.DATA_CACHE.getColorStrip(platformId).resourceLocation;
            RenderTrains.scheduleRender(strip, false, RenderTrains.QueuedRenderLayer.EXTERIOR,
                    (matrices, vertexConsumer) -> {
                        stored.transform(matrices);
                        IDrawing.drawTexture(matrices, vertexConsumer,
                                isLeft ? this.sidePadding : 0.0f, 0.75f, 0.0f,
                                isRight ? 1.0f - this.sidePadding : 1.0f, 0.78125f, 0.0f,
                                facing, color, light);
                        IDrawing.drawTexture(matrices, vertexConsumer,
                                isRight ? 1.0f - this.sidePadding : 1.0f, 0.75f, 0.125f,
                                isLeft ? this.sidePadding : 0.0f, 0.78125f, 0.125f,
                                facing, color, light);
                        matrices.pop();
                    });
        } catch (final Throwable ignored) {
            // 色带画不出来不影响线路图。
        }
    }
}
