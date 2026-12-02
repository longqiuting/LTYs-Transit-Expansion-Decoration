// 半高 APG 玻璃渲染器：MTR 的 RenderAPGGlass，但“哪一段画什么”由 SegmentPlanner 按方块位置决定。
//
// 与吊板同一套思路（见 XiamenPsdTopRenderer 的类注释）：
//   · 厦门方块：线路图把分段映射成 MTR 的 RenderType.ROUTE 直接返回，画面由 MTR 画；
//     站名段（白底黑字）/ 方向段由本类自己 scheduleRender（见 renderStationNamePanel / renderOwnPanel）；
//   · 深圳方块：getRenderType 仍返回 NONE（绕开 MTR 的 route map / direction arrow），
//     在 renderAdditional 里用 ShenzhenRouteCache 的 ResourceLocation 自己 scheduleRender。
//
// 玻璃的分段是 12 格三循环（两条轴同时取模，与吊板同一套“站台沿线位置”）：
// Math.floorMod(x + z, 12) < 4 → ROUTE，< 8 → STATION，否则 DIRECTION。
// 内容只落在**上半格**（见 isContentHalf）；下半格不画，避免整块面板被拉长一倍。
//
// Forge 版差异（只在 API，几何 / 分段 / 缓存逻辑一字未改）：
//   BlockView → BlockGetter、Identifier → ResourceLocation、HALF / SIDE_EXTENDED 走 IBlock 常量、
//   net.minecraft.block.enums.DoubleBlockHalf → net.minecraft.world.level.block.state.properties.DoubleBlockHalf。
//   renderAdditional 的参数名在反编译树里是 light/overlay/rh/rv，实际语义是
//   leftBlocks / rightBlocks / facing / color / light（核对 RenderRouteBase#render 字节码的压栈顺序）。
package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.IBlock;
import mtr.client.ClientData;
import mtr.client.IDrawing;
import mtr.render.RenderAPGGlass;
import mtr.render.RenderRouteBase;
import mtr.render.RenderTrains;
import mtr.render.StoredMatrixTransformations;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * 半高 APG 玻璃的渲染器。
 *
 * <ul>
 *   <li><b>厦门</b>：线路图 / 站名返回 MTR 的 {@link RenderRouteBase.RenderType}，画面由 MTR 自己画，
 *       只多一层 {@link XiamenRouteScope} 作用域标记；<b>「往 XX 方向」段改为本模组自绘</b>
 *       （{@link XiamenDirectionArrow}，缓存键带 {@code xm}）；</li>
 *   <li><b>深圳</b>：线路图 / 「往 XX 方向」两段按 MTR 的 8 格公式自动交替，
 *       贴图全部来自 {@link ShenzhenRouteCache}，完全不碰 MTR 的 route map。</li>
 * </ul>
 */
public class XiamenApgGlassRenderer extends RenderAPGGlass {

    /** 这一格玻璃属于哪一段：{@code getRenderType} 记下、{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal<>();

    /** 厦门方向段：{@code getRenderType} 判定为 DIRECTION 时记下，{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> XM_DIRECTION = new ThreadLocal<>();

    /**
     * 厦门「本站站名」段：{@code getRenderType} 判定为 STATION 时记下，{@code renderAdditional} 取用。
     *
     * <p>这一段<b>不再交给 MTR 的 {@code RenderType.STATION_NAME}</b>，原因见
     * {@link #renderStationNamePanel} 的注释（MTR 那张站名图是透明底 + 白字）。</p>
     */
    private static final ThreadLocal<Boolean> XM_STATION = new ThreadLocal<>();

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
     * <p>它和深圳普通玻璃是同一套方块类、同一套属性 / 模型，唯一区别就是这个实例上的
     * {@link XiamenPsdBlocks.ApgGlass#isPlain()} 标记。命中时
     * {@link #getRenderType} 返回 {@code NONE}、{@link #renderAdditional} 直接 return ——
     * 线路图 / 站名 / 方向箭头 / 色带一样都不画，画面只剩 blockstate 里的透明玻璃模型。</p>
     */
    private static boolean isPlainGlass(final BlockState state) {
        return state != null
                && state.getBlock() instanceof XiamenPsdBlocks.ApgGlass glass
                && glass.isPlain();
    }

    /**
     * 内容画在哪一半：<b>上半格</b>。
     *
     * <p>这不是照抄 MTR 的 {@code HALF == LOWER → NONE}，而是先定下<b>我们自己的</b>几何：
     * APG 玻璃两格高，MTR 的线路图 / 色带 / 站名全部按「上半格」那 16px 的局部坐标画
     * （{@code RenderAPGGlass} 的 {@code topPadding = 8/16}、{@code bottomPadding = 4/16}、
     * 色带在 {@code y = 0.75~0.78125}，都是以上半格为原点）——所以内容属于上半格。
     * 下半格如果再画一遍，同一块面板会从 y=0 铺到 y=2，看上去“被拉长一倍”。</p>
     *
     * <p>分段（线路图 / 站名 / 往XX方向）照样按坐标算，<b>与上下半无关</b>：
     * 只是“这一格要不要落笔”由这里决定。</p>
     */
    private static boolean isContentHalf(final BlockState state) {
        return IBlock.getStatePropertySafe(state, IBlock.HALF) == DoubleBlockHalf.UPPER;
    }

    /**
     * 分段 → MTR 的 RenderType（厦门那条路：让 MTR 自己画）。
     *
     * <p>现在只有线路图还走这里：站名段（白底黑字）与方向段都由本类自己画，在
     * {@link #getRenderType} 里已经提前返回 {@code NONE}，不会落到这个 switch 上。</p>
     */
    private static RenderRouteBase.RenderType mtrType(final SegmentPlanner.Segment segment) {
        if (segment == null) {
            return RenderRouteBase.RenderType.NONE;
        }
        switch (segment) {
            case ROUTE:
                return RenderRouteBase.RenderType.ROUTE;
            case STATION:
            default:
                return RenderRouteBase.RenderType.NONE;
        }
    }

    @Override
    protected RenderRouteBase.RenderType getRenderType(final BlockGetter world, final BlockPos pos,
                                                       final BlockState state) {
        // 三档内容由我们自己的分段逻辑决定（与 MTR 的 HALF==LOWER → NONE 无关）。
        // 注意 pos 是 MTR 传进来的「整段最左/最前一格」——整段共用一张图，段内每一格同值。
        final SegmentPlanner.Segment segment = SegmentPlanner.forGlass(pos.getX(), pos.getZ());
        final SegmentPlanner.Segment drawSegment = isContentHalf(state) ? segment : null;
        // ★ 深圳纯玻璃：什么都不画（MTR 的 route map / 站名 / 方向箭头 / 色带全部跳过）。
        if (isPlainGlass(state)) {
            XM_DIRECTION.remove();
            XM_STATION.remove();
            SZ_SEGMENT.remove();
            return RenderRouteBase.RenderType.NONE;
        }
        // ★ 深圳：直接 NONE —— 不请求 MTR 的 route map / direction arrow。
        if (isShenzhen(state)) {
            XM_DIRECTION.remove();
            XM_STATION.remove();
            SZ_SEGMENT.set(drawSegment);
            return RenderRouteBase.RenderType.NONE;
        }
        // ★ 厦门：方向段也自己画（下一站 + 方向 + 箭头），不再走 MTR 的 RenderType.ARROW。
        if (drawSegment == SegmentPlanner.Segment.DIRECTION) {
            XM_STATION.remove();
            XM_DIRECTION.set(drawSegment);
            return RenderRouteBase.RenderType.NONE;
        }
        // ★ 厦门：站名段自己画白底黑字那一张（MTR 的 STATION_NAME 是透明底白字，白底会丢）。
        if (drawSegment == SegmentPlanner.Segment.STATION) {
            XM_DIRECTION.remove();
            XM_STATION.set(Boolean.TRUE);
            return RenderRouteBase.RenderType.NONE;
        }
        XM_DIRECTION.remove();
        XM_STATION.remove();
        XiamenRouteScope.push(true);
        // Forge 版 XiamenRouteScope 的缓存键只带 active()（品牌 / 部件不进键），故不调 brand(...) / kind(...)。
        // v7：同吊板 —— 记下这一格的方向（玻璃的 ARROW_DIRECTION 在 BlockAPGGlass 上）。
        XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
        // 厦门：剩下的两段仍由 MTR 自己画，画面一点没改。
        return mtrType(drawSegment);
    }

    /**
     * 玻璃上「站名」那一段画什么。
     *
     * <p>MTR 的 {@code RenderAPGGlass} 没重写这个方法（基类返回 {@code null}），
     * {@code RenderRouteBase#render} 拿不到站名时<b>退化成方向箭头</b> ——
     * 结果玻璃上的三档循环在画面上只剩两档（线路图 / 箭头）。这里补上站名，
     * 和吊板（{@code RenderPSDTop} 的同名方法）走同一份数据：站台 id → 车站名。</p>
     */
    @Override
    protected String getStationNameForRendering(final long platformId) {
        final mtr.data.Station station =
                mtr.client.ClientData.DATA_CACHE.platformIdToStation.get(platformId);
        return station == null ? null : station.name;
    }

    @Override
    protected void renderAdditional(final StoredMatrixTransformations storedMatrixTransformations,
                                    final long platformId, final BlockState state,
                                    final int leftBlocks, final int rightBlocks,
                                    final Direction facing, final int color, final int light) {
        // 深圳纯玻璃：不画内容（也不画色带）。
        if (isPlainGlass(state)) {
            XM_DIRECTION.remove();
            XM_STATION.remove();
            SZ_SEGMENT.remove();
            return;
        }
        if (isShenzhen(state)) {
            renderOwnPanel(storedMatrixTransformations, platformId, state, SZ_SEGMENT.get(),
                    true, leftBlocks, rightBlocks, facing, color, light);
            return;
        }
        final SegmentPlanner.Segment xiamenDirection = XM_DIRECTION.get();
        if (xiamenDirection != null) {
            // 厦门方向段：用自己的贴图；没有 push 作用域，所以不走 pop。
            XM_DIRECTION.remove();
            renderOwnPanel(storedMatrixTransformations, platformId, state, xiamenDirection,
                    false, leftBlocks, rightBlocks, facing, color, light);
            return;
        }
        if (Boolean.TRUE.equals(XM_STATION.get())) {
            // 厦门站名段：白底黑字（底烘在贴图里），同样没有 push 作用域，不走 pop。
            XM_STATION.remove();
            renderStationNamePanel(storedMatrixTransformations, platformId, state,
                    leftBlocks, rightBlocks, facing, color, light);
            return;
        }
        try {
            super.renderAdditional(storedMatrixTransformations, platformId, state,
                    leftBlocks, rightBlocks, facing, color, light);
        } finally {
            XiamenRouteScope.pop();
        }
    }

    /**
     * 本模组自己画的段：按 {@link SegmentPlanner} 选的段取一张自己的贴图，画在 MTR 原本放 route map 的
     * 那块面上（z = 0），几何 / UV 与 {@code RenderRouteBase#render} 完全一致。
     *
     * @param shenzhen {@code true} = 深圳品牌（走 sz 缓存键），{@code false} = 厦门品牌（走 xm 缓存键）
     */
    private void renderOwnPanel(final StoredMatrixTransformations stored, final long platformId,
                                final BlockState state, final SegmentPlanner.Segment segment,
                                final boolean shenzhen, final int leftBlocks, final int rightBlocks,
                                final Direction facing, final int color, final int light) {
        // 下半段 / 单格：MTR 不画面板，这里也不画。
        if (segment == null
                || IBlock.getStatePropertySafe(state, IBlock.SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
            return;
        }
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (!(width > 0.0f) || !(height > 0.0f)) {
            return;
        }
        final float aspect = width / height;
        final int arrowDirection = XiamenRouteScope.arrowOf(state);

        final ResourceLocation texture;
        switch (segment) {
            case DIRECTION:
                // 方向段：品牌决定用哪张缓存（sz_d… / xm_d…），两款的图不会互相顶。
                texture = shenzhen
                        ? ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, false)
                        : ShenzhenRouteCache.xiamenDirectionArrow(platformId, arrowDirection, aspect, false);
                break;
            case STATION:
                // 玻璃：白底。
                texture = ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, false);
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

        // 玻璃下沿那条细色带：与 MTR 的 RenderAPGGlass#renderAdditional 同一位置、同一画法
        // （它只画色带 + 单行站名；单行站名会盖住我们的画面，所以那一步不再调用）。
        renderColorStrip(stored, platformId, state, facing, color, light);
    }

    /**
     * 厦门「本站站名」段：<b>白底黑字</b>的站名条。
     *
     * <h2>为什么不能交给 MTR 的 {@code RenderType.STATION_NAME}</h2>
     * <p>那条路取的是 {@code RouteMapGenerator#generateStationName} 的位图，而它
     * <b>第一笔就是 {@code fillRect(0, 0, width, height, 0)}——整张图铺透明</b>，再用
     * {@code textColor = -1}（白）写字；{@code RenderRouteBase#render} 随后把这张图用
     * {@code -16777216}（黑，alpha=255）着色，于是玻璃上只剩「黑字」，<b>底是空的</b>。</p>
     *
     * <p>MTR 自己的 APG 玻璃永远不返回 {@code STATION_NAME}（只返回 ROUTE / ARROW），
     * 所以这个透明底在 MTR 那边从来没暴露过；是厦门分段引入这条分支后才显形的。
     * 另外 {@code RenderAPGGlass#renderAdditional} 里那张 {@code getSingleRowStationName}
     * （真的是白底黑字）是<b>反向 UV 画在玻璃另一侧</b>的，站台这一侧看不到。</p>
     *
     * <h2>这里怎么画</h2>
     * <p>直接取 MTR 的 {@code getSingleRowStationName(platformId, aspect)}：它
     * {@code fillRect(..., -1)} —— <b>整张图铺不透明纯白</b>，再写 {@code -16777216} 黑字。
     * 白底是<b>烘进贴图</b>的，不经过任何 transparent 分支，也不依赖
     * {@code RenderRouteBase.transparentWhite} 字段。几何 / UV 与
     * {@link #renderOwnPanel} 完全一致（同一个面板面、同一套 leftBlocks / rightBlocks 切片）。</p>
     */
    private void renderStationNamePanel(final StoredMatrixTransformations stored, final long platformId,
                                        final BlockState state, final int leftBlocks, final int rightBlocks,
                                        final Direction facing, final int color, final int light) {
        // 下半段 / 单格：MTR 不画面板，这里也不画。
        if (IBlock.getStatePropertySafe(state, IBlock.SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
            return;
        }
        // 站台没对应车站（数据还没同步）：不画，免得留一块没字的白板。
        if (ClientData.DATA_CACHE.platformIdToStation.get(platformId) == null) {
            return;
        }
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (!(width > 0.0f) || !(height > 0.0f)) {
            return;
        }
        final ResourceLocation texture = ClientData.DATA_CACHE
                .getSingleRowStationName(platformId, width / height).resourceLocation;
        if (texture != null) {
            drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width);
        }
        renderColorStrip(stored, platformId, state, facing, color, light);
    }

    /**
     * 把一张面板贴图铺在 MTR 原本放 route map 的那块面上（z = 0），几何 / UV 与
     * {@code RenderRouteBase#render} 完全一致 —— 自己画的三种段（线路图 / 站名 / 方向）共用。
     */
    private void drawPanel(final StoredMatrixTransformations stored, final ResourceLocation texture,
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
                    matrices.popPose();
                });
    }

    /** MTR 的 APG 玻璃色带（0.75 ~ 0.78125，正面 + 背面两层）。 */
    private void renderColorStrip(final StoredMatrixTransformations stored, final long platformId,
                                  final BlockState state, final Direction facing,
                                  final int color, final int light) {
        try {
            final boolean isLeft = isLeft(state);
            final boolean isRight = isRight(state);
            final ResourceLocation strip = ClientData.DATA_CACHE.getColorStrip(platformId).resourceLocation;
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
                        matrices.popPose();
                    });
        } catch (final Throwable ignored) {
            // 色带画不出来不影响线路图。
        }
    }

    /** 箭头朝左？{@code ARROW_DIRECTION} 的 bit0 = 左、bit1 = 右；都为 0 时按行进方向默认朝右。 */
    private static boolean leftward(final int arrowDirection) {
        return (arrowDirection & 1) != 0 && (arrowDirection & 2) == 0;
    }
}
