// 半高 APG 玻璃渲染器：MTR 的 RenderAPGGlass 子类，但“哪一段画什么”由本模组自己决定。
//
// 两条路，互不影响：
//
//   · 厦门（本模组的半高玻璃）
//       正面：按 SegmentPlanner 的 12 格三循环分段（floorMod(x + z, 12) → 线路图 / 站名 / 方向）：
//           线路图段 → 仍交给 MTR 的 render() 画，但 getRenderType 里 push 了 XiamenRouteScope
//                      （brand=xiamen / kind=glass），MTR 那张 route map 会被 XiamenRouteStrip
//                      换成厦门款；
//           站名段   → 本类自绘厦门款站名板（白底 + 中文大 + 英文小）；
//           方向段   → 本类自绘厦门款「往 XX 方向」（xm_d… 缓存键）。
//       背面：每一格（上半格）都画厦门款站名板（ShenzhenRouteCache#xiamenStationPanel），
//             <b>与正面是什么段完全无关</b>。
//       绝不调 super.renderAdditional —— MTR 会在 z = 0.125 再画一张它自己的单行站名，
//       正好盖在我们的背面站名板上。
//
//   · 深圳（品牌 shenzhen）
//       getRenderType 仍返回 NONE（绕开 MTR 的 route map / direction arrow），
//       分段（线路图 / 站名 / 往XX方向）按 SegmentPlanner 的 12 格三循环由本类自己 scheduleRender，
//       贴图全部来自 ShenzhenRouteCache；背面同样补一层厦门款站名板。
//
// 内容只落在**上半格**（见 isContentHalf）：APG 玻璃两格高，MTR 的 topPadding / bottomPadding /
// 色带坐标都是以上半格为原点算的；下半格再画一遍，同一块面板会从 y=0 铺到 y=2，看上去被拉长一倍。
package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.IBlock;
import mtr.client.ClientData;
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
 * <ul>
 *   <li><b>厦门</b>：正面按 {@link SegmentPlanner} 分段 —— 线路图段由 MTR 画（经
 *       {@link XiamenRouteScope} 换成厦门款）、站名段 / 方向段由本类自绘；
 *       背面<b>每一格</b>都画厦门款站名板（{@link ShenzhenRouteCache#xiamenStationPanel}），
 *       不看分段、不调 super。</li>
 *   <li><b>深圳</b>：线路图 / 站名 / 「往 XX 方向」三档全部自绘，贴图来自
 *       {@link ShenzhenRouteCache}，完全不碰 MTR 的 route map。</li>
 * </ul>
 */
public class XiamenApgGlassRenderer extends RenderAPGGlass {

    /** 深圳玻璃的分段：{@code getRenderType} 记下、{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal<>();

    /** 厦门方向段：{@code getRenderType} 判定为 DIRECTION 时记下，{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> XM_DIRECTION = new ThreadLocal<>();

    /** 厦门站名段：{@code getRenderType} 判定为 STATION 时记下，{@code renderAdditional} 取用。 */
    private static final ThreadLocal<Boolean> XM_STATION = new ThreadLocal<>();

    /**
     * 这一次渲染有没有 push {@link XiamenRouteScope}（线路图段）。
     *
     * <p>原来 push 之后靠 {@code super.renderAdditional} 的 finally 里 pop；现在不调 super 了，
     * 所以单独记一个标记，在 {@link #renderAdditional} 的 finally 里严格配对 pop。</p>
     */
    private static final ThreadLocal<Boolean> XM_SCOPE = new ThreadLocal<>();

    public XiamenApgGlassRenderer(final BlockEntityRenderDispatcher dispatcher) {
        super(dispatcher);
    }

    /** 这一格是不是深圳版本的门（由方块实例上的线路品牌决定）。 */
    private static boolean isShenzhen(final BlockState state) {
        return state != null && "shenzhen".equals(XiamenObjects.lineOf(state.getBlock()).brand);
    }

    /**
     * 这一格是不是「无线路图」的纯玻璃（深圳半高玻璃 plain 版）。
     *
     * <p>命中时 {@link #getRenderType} 返回 {@code NONE}、{@link #renderAdditional} 直接 return ——
     * 线路图 / 站名 / 方向箭头 / 色带一样都不画，画面只剩 blockstate 里的透明玻璃模型。
     */
    private static boolean isPlainGlass(final BlockState state) {
        return state != null
                && state.getBlock() instanceof XiamenPsdBlocks.ApgGlass glass
                && glass.isPlain();
    }

    /**
     * 内容画在哪一半：<b>上半格</b>。
     *
     * <p>APG 玻璃两格高，MTR 的线路图 / 色带 / 站名全部按「上半格」那 16px 的局部坐标画
     * （{@code topPadding = 8/16}、{@code bottomPadding = 4/16}、色带在 {@code y = 0.75~0.78125}），
     * 所以内容属于上半格；下半格再画一遍会让面板被拉长一倍。</p>
     */
    private static boolean isContentHalf(final BlockState state) {
        return IBlock.getStatePropertySafe(state, HALF) == DoubleBlockHalf.UPPER;
    }

    /** 分段 → MTR 的 RenderType。厦门只有线路图段还走 MTR；站名段 / 方向段已提前返回 NONE。 */
    private static RenderRouteBase.RenderType mtrType(final SegmentPlanner.Segment segment) {
        if (segment == null) {
            return RenderRouteBase.RenderType.NONE;
        }
        switch (segment) {
            case ROUTE:
                return RenderRouteBase.RenderType.ROUTE;
            case STATION:
            case DIRECTION:
            default:
                return RenderRouteBase.RenderType.NONE;
        }
    }

    /** 清掉三个厦门 ThreadLocal（不动已经 push 的作用域，作用域只在 ROUTE 那条路上）。 */
    private static void clearXiamenState() {
        XM_DIRECTION.remove();
        XM_STATION.remove();
        XM_SCOPE.remove();
    }

    @Override
    protected RenderRouteBase.RenderType getRenderType(final BlockView world, final BlockPos pos,
                                                       final BlockState state) {
        // 三档内容由我们自己的分段逻辑决定（与 MTR 的 HALF==LOWER → NONE 无关）。
        // 注意 pos 是 MTR 传进来的「整段最左/最前一格」——整段共用一张图，段内每一格同值。
        final SegmentPlanner.Segment segment = SegmentPlanner.forGlass(pos.getX(), pos.getZ());
        final SegmentPlanner.Segment drawSegment = isContentHalf(state) ? segment : null;

        if (isPlainGlass(state)) {
            clearXiamenState();
            SZ_SEGMENT.remove();
            return RenderRouteBase.RenderType.NONE;
        }
        // ★ 深圳：直接 NONE —— 不请求 MTR 的 route map / direction arrow，分段自己记下来。
        if (isShenzhen(state)) {
            clearXiamenState();
            SZ_SEGMENT.set(drawSegment);
            return RenderRouteBase.RenderType.NONE;
        }
        SZ_SEGMENT.remove();

        // ★ 厦门方向段：自己画（下一站 + 方向 + 箭头），不走 MTR 的 RenderType.ARROW。
        if (drawSegment == SegmentPlanner.Segment.DIRECTION) {
            XM_STATION.remove();
            XM_SCOPE.remove();
            XM_DIRECTION.set(drawSegment);
            return RenderRouteBase.RenderType.NONE;
        }
        // ★ 厦门站名段：自己画厦门款站名板，不走 MTR 的 STATION_NAME（透明底白字）。
        if (drawSegment == SegmentPlanner.Segment.STATION) {
            XM_DIRECTION.remove();
            XM_SCOPE.remove();
            XM_STATION.set(Boolean.TRUE);
            return RenderRouteBase.RenderType.NONE;
        }

        // ★ 厦门线路图段（以及下半格 / 单格的兜底）：只把作用域压上，让 MTR 的 route map
        //   走 XiamenRouteStrip 的厦门款。下半格 drawSegment 为 null，mtrType 返回 NONE，不画。
        XM_DIRECTION.remove();
        XM_STATION.remove();
        XiamenRouteScope.push(true);
        XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
        XiamenRouteScope.kind("glass");
        XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
        XM_SCOPE.set(Boolean.TRUE);
        return mtrType(drawSegment);
    }

    @Override
    protected void renderAdditional(final StoredMatrixTransformations storedMatrixTransformations,
                                    final long platformId, final BlockState state,
                                    final int leftBlocks, final int rightBlocks,
                                    final Direction facing, final int color, final int light) {
        // 深圳纯玻璃：不画内容（也不画色带）。
        if (isPlainGlass(state)) {
            clearXiamenState();
            SZ_SEGMENT.remove();
            return;
        }
        if (isShenzhen(state)) {
            final SegmentPlanner.Segment segment = SZ_SEGMENT.get();
            SZ_SEGMENT.remove();
            renderOwnPanel(storedMatrixTransformations, platformId, state, segment,
                    true, leftBlocks, rightBlocks, facing, color, light);
            return;
        }

        final SegmentPlanner.Segment xmDirection = XM_DIRECTION.get();
        final boolean xmStation = Boolean.TRUE.equals(XM_STATION.get());
        final boolean scoped = Boolean.TRUE.equals(XM_SCOPE.get());
        XM_DIRECTION.remove();
        XM_STATION.remove();
        XM_SCOPE.remove();
        try {
            if (xmDirection != null) {
                renderOwnPanel(storedMatrixTransformations, platformId, state, xmDirection,
                        false, leftBlocks, rightBlocks, facing, color, light);
                return;
            }
            if (xmStation) {
                renderStationNamePanel(storedMatrixTransformations, platformId, state,
                        leftBlocks, rightBlocks, facing, color, light);
                return;
            }
            // ★ 厦门线路图段：正面已由 MTR 的 render() 用厦门款 route map 画在 z = 0 上了。
            //   这里只补背面的厦门款站名板 + 下沿色带 —— 不调 super，MTR 的单行站名不会出现。
            if (isContentHalf(state)) {
                renderBackStationNameAndStrip(storedMatrixTransformations, platformId, state,
                        leftBlocks, rightBlocks, facing, color, light);
            }
        } finally {
            if (scoped) {
                XiamenRouteScope.pop();
            }
        }
    }

    /**
     * 本模组自己画的段（深圳三档 / 厦门方向段）：按 {@link SegmentPlanner} 选的段取一张自己的贴图，
     * 画在 MTR 原本放 route map 的那块面上（z = 0），几何 / UV 与 {@code RenderRouteBase#render} 一致；
     * 随后<b>无条件</b>补一层背面厦门款站名板（与正面是什么段无关）。
     *
     * @param shenzhen {@code true} = 深圳品牌（走 sz 缓存键），{@code false} = 厦门品牌（走 xm 缓存键）
     */
    private void renderOwnPanel(final StoredMatrixTransformations stored, final long platformId,
                                final BlockState state, final SegmentPlanner.Segment segment,
                                final boolean shenzhen, final int leftBlocks, final int rightBlocks,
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
            case DIRECTION:
                // 方向段：品牌决定用哪张缓存（sz_d… / xm_d…），两款的图不会互相顶。
                texture = shenzhen
                        ? ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, false)
                        : ShenzhenRouteCache.xiamenDirectionArrow(platformId, arrowDirection, aspect, false);
                break;
            case STATION:
                // 玻璃：白底；深圳用深圳款，厦门用厦门款站名板。
                texture = shenzhen
                        ? ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, false)
                        : xiamenStationBoard(platformId, aspect);
                break;
            case ROUTE:
            default:
                // 线路图：方向（0/1/2/3）直接进缓存键 + paint 的参数，不在生成之后再镜像。玻璃：白底。
                texture = ShenzhenRouteCache.routeMap(platformId, arrowDirection, aspect, false);
                break;
        }
        if (texture != null) {
            drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width);
        }
        // 背面（玻璃另一侧）：每一格都画厦门款站名板，与正面是什么段无关。
        drawBackStationName(stored, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);

        // 玻璃下沿那条细色带：与 MTR 的 RenderAPGGlass#renderAdditional 同一位置、同一画法。
        renderColorStrip(stored, platformId, state, facing, color, light);
    }

    /**
     * 厦门「本站站名」段：正面画厦门款站名板（白底 + 中文大 + 英文小），背面再补一层同样的站名板。
     *
     * <p>不交给 MTR 的 {@code RenderType.STATION_NAME}：那条路取的是
     * {@code RouteMapGenerator#generateStationName}，整张图先铺透明再用白字写，最后被
     * {@code RenderRouteBase#render} 用黑色着色 —— 玻璃上只剩黑字、底是空的。</p>
     */
    private void renderStationNamePanel(final StoredMatrixTransformations stored, final long platformId,
                                        final BlockState state, final int leftBlocks, final int rightBlocks,
                                        final Direction facing, final int color, final int light) {
        // 下半段 / 单格：MTR 不画面板，这里也不画。
        if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
            return;
        }
        if (platformId == 0L) {
            return;
        }
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (!(width > 0.0f) || !(height > 0.0f)) {
            return;
        }
        final float aspect = width / height;
        final Identifier panel = xiamenStationBoard(platformId, aspect);
        if (panel != null) {
            // 正面：MTR 放 route map 的那块面。
            drawPanel(stored, panel, leftBlocks, rightBlocks, facing, color, light, width, false);
        }
        // 背面：玻璃另一侧，每一格都有字（与正面是否画得出来无关，取不到图就跳过）。
        drawBackStationName(stored, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);
        // 下沿色带（正面 + 背面两层，与 MTR 同位置）。
        renderColorStrip(stored, platformId, state, facing, color, light);
    }

    /** 厦门款站名板：先线路数据版，再「只读站名」版，取不到就返回 null（宁可不画，也不调 super）。 */
    private static Identifier xiamenStationBoard(final long platformId, final float aspect) {
        // 玻璃上不区分方向（四个 ARROW_DIRECTION 画出来完全一样），一律用 0，缓存只存一张。
        final Identifier panel = ShenzhenRouteCache.xiamenStationPanel(platformId, 0, aspect, false);
        if (panel != null) {
            return panel;
        }
        return ShenzhenRouteCache.xiamenStationName(platformId, aspect, false);
    }

    /**
     * 线路图段的背面：MTR 的 render() 只画正面（z = 0），背面这块由我们补。
     *
     * <p>每一格都画厦门款站名板 + 下沿色带；单格不画（与 MTR 一致）。<b>不调 super</b>。</p>
     */
    private void renderBackStationNameAndStrip(final StoredMatrixTransformations stored, final long platformId,
                                               final BlockState state, final int leftBlocks, final int rightBlocks,
                                               final Direction facing, final int color, final int light) {
        if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
            return;
        }
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (!(width > 0.0f) || !(height > 0.0f)) {
            return;
        }
        drawBackStationName(stored, platformId, width / height, leftBlocks, rightBlocks,
                facing, color, light, width);
        renderColorStrip(stored, platformId, state, facing, color, light);
    }

    /**
     * 玻璃<b>背面</b>那一层：每一格都画厦门款站名板（{@code xiamenStationPanel}，白底 + 中文大 + 英文小）。
     *
     * <p>不看正面是什么段；取不到图就跳过（绝不退到 MTR 的单行站名）。
     * z = 0.125，左右切片与 u 一起对调 → 从背面看字是正的。</p>
     */
    private void drawBackStationName(final StoredMatrixTransformations stored, final long platformId,
                                     final float aspect, final int leftBlocks, final int rightBlocks,
                                     final Direction facing, final int color, final int light,
                                     final float width) {
        final Identifier back = ShenzhenRouteCache.xiamenStationPanel(platformId, 0, aspect, false);
        if (back == null) {
            return;
        }
        drawPanel(stored, back, leftBlocks, rightBlocks, facing, color, light, width, true);
    }

    /**
     * 把一张面板贴图铺在 MTR 原本放 route map 的那块面上（z = 0），几何 / UV 与
     * {@code RenderRouteBase#render} 完全一致 —— 自己画的这些段共用。
     */
    private void drawPanel(final StoredMatrixTransformations stored, final Identifier texture,
                           final int leftBlocks, final int rightBlocks, final Direction facing,
                           final int color, final int light, final float width) {
        drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width, false);
    }

    /**
     * 画一层面板：正面（{@code z = 0}）或背面（{@code z = 0.125}）。
     *
     * <h2>背面怎么画（照抄 MTR 的 {@code RenderAPGGlass#renderAdditional}）</h2>
     * <ul>
     *   <li><b>z 从 0 变成 0.125</b>（玻璃另一面，1/8 格）；</li>
     *   <li><b>左右切片对调</b>：{@code x1 = 1 - (rightBlocks == 0 ? sidePadding : 0)}、
     *       {@code x2 = leftBlocks == 0 ? sidePadding : 0}；</li>
     *   <li><b>u 也跟着对调</b>：{@code u1 = (rightBlocks - pad) / width}、
     *       {@code u2 = (width - leftBlocks + pad) / width}；</li>
     *   <li>facing 参数<b>不变</b>（还是基类传进来的 {@code facing.getOpposite()}）。</li>
     * </ul>
     * <p>x 与 u 一起反过来 ⇒ 从背面看字是<b>正的</b>（不是镜像）。</p>
     */
    private void drawPanel(final StoredMatrixTransformations stored, final Identifier texture,
                           final int leftBlocks, final int rightBlocks, final Direction facing,
                           final int color, final int light, final float width,
                           final boolean back) {
        final float z = back ? 0.125f : 0.0f;
        RenderTrains.scheduleRender(texture, false, RenderTrains.QueuedRenderLayer.EXTERIOR,
                (matrices, vertexConsumer) -> {
                    stored.transform(matrices);
                    if (back) {
                        IDrawing.drawTexture(matrices, vertexConsumer,
                                1.0f - (rightBlocks == 0 ? this.sidePadding : 0.0f),
                                this.topPadding, z,
                                leftBlocks == 0 ? this.sidePadding : 0.0f,
                                1.0f - this.bottomPadding, z,
                                ((float) rightBlocks - (rightBlocks == 0 ? 0.0f : this.sidePadding))
                                        / width, 0.0f,
                                (width - (float) leftBlocks
                                        + (leftBlocks == 0 ? 0.0f : this.sidePadding)) / width,
                                1.0f,
                                facing, color, light);
                    } else {
                        IDrawing.drawTexture(matrices, vertexConsumer,
                                leftBlocks == 0 ? this.sidePadding : 0.0f, this.topPadding, z,
                                1.0f - (rightBlocks == 0 ? this.sidePadding : 0.0f),
                                1.0f - this.bottomPadding, z,
                                ((float) leftBlocks - (leftBlocks == 0 ? 0.0f : this.sidePadding))
                                        / width, 0.0f,
                                (width - (float) rightBlocks
                                        + (rightBlocks == 0 ? 0.0f : this.sidePadding)) / width,
                                1.0f,
                                facing, color, light);
                    }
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
            final Identifier strip = ClientData.DATA_CACHE.getColorStrip(platformId).resourceLocation;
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
            // 色带画不出来不影响面板。
        }
    }
}
