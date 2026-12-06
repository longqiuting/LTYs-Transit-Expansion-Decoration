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
import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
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
 *
 * <p><b>深圳</b>（方块品牌 {@code shenzhen}）走 {@code ShenzhenRouteCache} 的独立贴图：
 * {@code getRenderType} 返回 {@link mtr.render.RenderRouteBase.RenderType#NONE}，
 * 三种段各取一张自己生成的图 scheduleRender —— 一次都不请求 MTR 的 route map。
 * <b>深圳纯玻璃</b>（{@code apg_glass_shenzhen_plain}）则一样都不画，只剩透明玻璃模型。
 */
public class XiamenApgGlassRenderer extends RenderAPGGlass {

    /** 这一格玻璃属于哪一段：{@code getRenderType} 记下、{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SEGMENT = new ThreadLocal<>();

    /** 深圳玻璃的分段：与 SEGMENT 分开存（深圳走自己的贴图缓存，不 push 厦门作用域）。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal<>();

    public XiamenApgGlassRenderer(final BlockEntityRenderDispatcher dispatcher) {
        super(dispatcher);
    }

    /** 这一格是不是深圳版本的门的玻璃（由方块实例上的线路品牌决定）。 */
    private static boolean isShenzhen(final BlockState state) {
        return state != null && "shenzhen".equals(XiamenObjects.lineOf(state.getBlock()).brand);
    }

    /**
     * 这一格是不是「无线路图」的纯玻璃（深圳半高玻璃 plain 版）。
     *
     * <p>它和深圳普通玻璃是同一套方块类、同一套属性 / 模型，唯一区别就是这个实例上的
     * {@link XiamenPsdBlocks.ApgGlass#isPlain()} 标记。命中时 {@link #getRenderType} 返回
     * {@code NONE}、{@link #renderAdditional} 直接 return —— 线路图 / 站名 / 方向箭头 / 色带
     * 一样都不画，画面只剩 blockstate 里的透明玻璃模型。
     */
    private static boolean isPlainGlass(final BlockState state) {
        return state != null
                && state.getBlock() instanceof XiamenPsdBlocks.ApgGlass glass
                && glass.isPlain();
    }

    /** 内容画在<b>上半格</b>：APG 玻璃两格高，MTR 的线路图 / 色带 / 站名全部以上半格为原点。 */
    private static boolean isContentHalf(final BlockState state) {
        return IBlock.getStatePropertySafe(state, HALF) == DoubleBlockHalf.UPPER;
    }

    @Override
    protected RenderRouteBase.RenderType getRenderType(final BlockView world, final BlockPos pos,
                                                       final BlockState state) {
        // 注意 pos 是 MTR 传进来的「整段最左/最前一格」——整段共用一张图，段内每一格同值。
        final SegmentPlanner.Segment segment = SegmentPlanner.forGlass(pos.getX(), pos.getZ());
        final SegmentPlanner.Segment drawSegment = isContentHalf(state) ? segment : null;
        // ★ 深圳纯玻璃：什么都不画（MTR 的 route map / 站名 / 方向箭头 / 色带全部跳过）。
        if (isPlainGlass(state)) {
            SEGMENT.remove();
            SZ_SEGMENT.remove();
            return RenderRouteBase.RenderType.NONE;
        }
        // ★ 深圳：直接 NONE —— 不请求 MTR 的 route map / direction arrow。
        if (isShenzhen(state)) {
            SEGMENT.remove();
            SZ_SEGMENT.set(drawSegment);
            return RenderRouteBase.RenderType.NONE;
        }
        // 三档内容都由本模组自绘（renderAdditional），MTR 不再画线路图 / 站名 / 方向箭头。
        SZ_SEGMENT.remove();
        SEGMENT.set(drawSegment);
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
        // 深圳纯玻璃：不画内容（也不画色带）。
        if (isPlainGlass(state)) {
            SEGMENT.remove();
            SZ_SEGMENT.remove();
            return;
        }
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
                    // 自绘「白底 + 黑字」两行站名（与 1.20.1 的 generateStationName 同版式）；
                    // 拿不到站名时退回 MTR 那张白底单行图。
                    texture = XiamenPanelCache.stationPlate(platformId, aspect, false);
                    if (texture == null) {
                        texture = XiamenPanelCache.stationName(platformId, aspect);
                    }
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

    /**
     * 深圳玻璃：线路图 / 站名 / 往 XX 方向三种段各取一张
     * {@link dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache} 的贴图（白底，玻璃是实心面板），
     * 画在 MTR 原本放 route map 的那块面上（z = 0），再补一条下沿色带。
     */
    private void renderShenzhenPanel(final StoredMatrixTransformations stored, final long platformId,
                                     final BlockState state, final SegmentPlanner.Segment segment,
                                     final int leftBlocks, final int rightBlocks,
                                     final Direction facing, final int color, final int light) {
        // 下半段 / 单格：MTR 不画面板，这里也不画。
        if (segment == null
                || IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
            return;
        }
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (!(width > 0.0f) || !(height > 0.0f)) {
            return;
        }
        final float aspect = width / height;
        final int arrowDirection = XiamenRouteScope.arrowOf(state);

        final Identifier texture;
        switch (segment) {
            case STATION:
                texture = ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, false);
                break;
            case DIRECTION:
                texture = ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, false);
                break;
            case ROUTE:
            default:
                texture = ShenzhenRouteCache.routeMap(platformId, arrowDirection, aspect, false);
                break;
        }
        if (texture != null) {
            drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width);
        }
        renderColorStrip(stored, platformId, state, facing, color, light);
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
