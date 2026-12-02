// 吊板渲染器：MTR 的 RenderPSDTop，但“哪一段画什么”由 SegmentPlanner 按方块位置决定。
//
// 为什么不能只是“给 MTR 的线路图换位图”（旧做法）：MTR 的路线图纹理是全局按
// platformId + 面板参数缓存的，而且是在 ForkJoinPool 线程上生成的 —— 同一站台同时有
// 厦门门和深圳门时，谁先生成就一直显示谁那张（深圳串成厦门）。方案 A 改成结构隔离：
//
//   · 厦门方块：把分段映射成 MTR 自己的 RenderType（ROUTE / STATION_NAME / ARROW）直接返回，
//     画面完全由 MTR 画 —— 零新绘制、零缓存改动，也就不可能串；
//   · 深圳方块：getRenderType 仍返回 NONE（绕开 MTR 的 route map / direction arrow），
//     在 renderAdditional 里用 ShenzhenRouteCache 的 ResourceLocation 自己 scheduleRender。
//
// 分段（两个品牌共用 SegmentPlanner，按方块位置算、不加任何新属性）：
//   门洞正上方 → 站名（固定，不参与循环）；其余位置 → floorMod(沿站台的那条坐标, 8) 二选一：
//   0..3 线路图 / 4..7 往XX方向。厦门和深圳走的是同一份判定，画面不会各走一套。
//
// Forge 版差异（只在 API，几何 / 分段 / 缓存逻辑一字未改）：
//   BlockView → BlockGetter、Identifier → ResourceLocation、Properties.HORIZONTAL_FACING →
//   BlockStateProperties.HORIZONTAL_FACING、net.minecraft.block.Block → net.minecraft.world.level.block.Block。
//   Forge 的 renderAdditional 参数名在反编译树里叫 light/overlay/rh/rv，实际语义与 Fabric 的
//   leftBlocks / rightBlocks / facing / color / light 完全一致（核对 RenderRouteBase#render 字节码：
//   调用点压栈顺序是 iload leftBlocks, iload rightBlocks, facing.getOpposite(), color, light）。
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
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 吊板（全高 PSD 的 {@code y+2}）渲染器。
 *
 * <ul>
 *   <li><b>厦门</b>：线路图 / 站名返回 MTR 的 {@link RenderRouteBase.RenderType}，画面由 MTR 自己画，
 *       外面套一层 {@link XiamenRouteScope} 作用域标记；<b>「往 XX 方向」段改为本模组自绘</b>
 *       （{@link XiamenDirectionArrow}，缓存键带 {@code xm}）；</li>
 *   <li><b>深圳</b>：{@link RenderRouteBase.RenderType#NONE} + {@link ShenzhenRouteCache}
 *       —— 三种段各用一张自己的贴图，完全不碰 MTR 的 route map。</li>
 * </ul>
 */
public class XiamenPsdTopRenderer extends RenderPSDTop {

    /** 这一格吊板属于哪一段：{@code getRenderType} 记下、{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal<>();

    /** 厦门方向段：{@code getRenderType} 判定为 DIRECTION 时记下，{@code renderAdditional} 取用。 */
    private static final ThreadLocal<SegmentPlanner.Segment> XM_DIRECTION = new ThreadLocal<>();

    public XiamenPsdTopRenderer(final BlockEntityRenderDispatcher dispatcher) {
        super(dispatcher);
    }

    /** 这一格是不是深圳版本的门（由方块实例上的线路品牌决定，白名单式，不做字符串猜测）。 */
    private static boolean isShenzhen(final BlockState state) {
        return state != null && "shenzhen".equals(XiamenObjects.lineOf(state.getBlock()).brand);
    }

    /**
     * 这一块吊板属于哪一段；{@code null} = 不画（MTR 对「端部玻璃上方的吊板」就是留空）。
     *
     * <p>{@code pos} 是 MTR 传进来的<b>整段最左/最前那一格</b>（{@code RenderRouteBase#render}
     * 用 {@code pos.offset(facing.getOpposite(), leftBlocks)} 调本方法），所以一次判定就是整段的面板
     * —— 和 MTR 的贴图宽度（整段共一张）对齐。</p>
     */
    private static SegmentPlanner.Segment segmentOf(final BlockGetter world, final BlockPos pos,
                                                    final BlockState state) {
        // MTR 的几何规则（与品牌无关）：不固定的吊板压在端部玻璃上时不画面板。
        final BlockPSDTop.EnumPersistent persistent =
                IBlock.getStatePropertySafe(state, BlockPSDTop.PERSISTENT);
        if (persistent == BlockPSDTop.EnumPersistent.NONE
                && world.getBlockState(pos.below()).getBlock() instanceof BlockPSDAPGGlassEndBase) {
            return null;
        }
        // 面板沿哪条轴排：面朝南北（z 轴）→ 整排沿 x；面朝东西（x 轴）→ 整排沿 z。
        final Direction facing = IBlock.getStatePropertySafe(state, BlockStateProperties.HORIZONTAL_FACING);
        final boolean runAlongX = facing.getAxis() == Direction.Axis.Z;
        return SegmentPlanner.forTop(pos.getX(), pos.getZ(), runAlongX, isAboveDoor(world, pos));
    }

    /**
     * 这块吊板是不是压在门洞上。
     *
     * <p><b>不再只看 {@code pos.below()} 一格</b>：吊板在 {@code y+2}，门扇占 {@code y+0 / y+1}
     * 两格，理论上 {@code pos.below()} 就是门的上半格 —— 但 APG（半高）那一支的玻璃比门矮，
     * 有时候吊板下面先是一格空气、再往下才是门；旧写法在这种堆法下永远判不出门洞，
     * 于是「站名」段掉回循环里（用户看到的「站名 / 线路图」交替）。</p>
     *
     * <p>现在的规则：<b>向下 1~3 格内只要有一格是屏蔽门（任意半格 / 任意品牌）就算门洞</b>。
     * 一旦遇到「不属于屏蔽门族」的方块（空气以外的普通方块、地面）就停 —— 免得穿楼层误判。</p>
     */
    private static boolean isAboveDoor(final BlockGetter world, final BlockPos pos) {
        BlockPos cursor = pos;
        for (int i = 0; i < 3; i++) {
            cursor = cursor.below();
            final BlockState below = world.getBlockState(cursor);
            final Block block = below.getBlock();
            if (block instanceof mtr.block.BlockPSDAPGDoorBase) {
                // 门扇任意半格（BlockPSDAPGDoorBase 的上下两格是同一个类的两个 HALF）。
                return true;
            }
            // 玻璃 / 端部 / 空气：继续往下找门；其他方块到此为止。
            if (!(block instanceof mtr.block.BlockPSDAPGBase) && !below.isAir()) {
                return false;
            }
        }
        return false;
    }

    /** 分段 → MTR 的 RenderType（厦门那条路：让 MTR 自己画；方向段已由本类接管，不再走这里）。 */
    private static RenderRouteBase.RenderType mtrType(final SegmentPlanner.Segment segment) {
        if (segment == null) {
            return RenderRouteBase.RenderType.NONE;
        }
        switch (segment) {
            case STATION:
                return RenderRouteBase.RenderType.STATION_NAME;
            case ROUTE:
            default:
                return RenderRouteBase.RenderType.ROUTE;
        }
    }

    @Override
    protected RenderRouteBase.RenderType getRenderType(final BlockGetter world, final BlockPos pos,
                                                       final BlockState state) {
        final SegmentPlanner.Segment segment = segmentOf(world, pos, state);
        // ★ 深圳：直接 NONE —— MTR 那段 getRouteMap / getDirectionArrow / getStationName 一次都不会被调用。
        if (isShenzhen(state)) {
            XM_DIRECTION.remove();
            SZ_SEGMENT.set(segment);
            return RenderRouteBase.RenderType.NONE;
        }
        // ★ 厦门：方向段也自己画（下一站 + 方向 + 箭头），不再走 MTR 的 RenderType.ARROW。
        if (segment == SegmentPlanner.Segment.DIRECTION) {
            XM_DIRECTION.set(segment);
            return RenderRouteBase.RenderType.NONE;
        }
        XM_DIRECTION.remove();
        XiamenRouteScope.push(true);
        // Forge 版 XiamenRouteScope 的缓存键只带 active()（品牌 / 部件不进键，见 ShenzhenRouteCache
        // 与 RouteMapCacheKeyMixin），所以这里不调 Fabric 的 brand(...) / kind(...)。
        // v7：把这一格方块的方向一起记下来（条带 / 终点三角的镜像规则由它决定）。
        XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
        // 厦门：剩下的两段仍由 MTR 自己画，画面一点没改。
        return mtrType(segment);
    }

    @Override
    protected void renderAdditional(final StoredMatrixTransformations storedMatrixTransformations,
                                    final long platformId, final BlockState state,
                                    final int leftBlocks, final int rightBlocks,
                                    final Direction facing, final int color, final int light) {
        if (isShenzhen(state)) {
            // 深圳走自己的贴图；不 push 过作用域，所以这里也不 pop。
            renderOwnPanel(storedMatrixTransformations, platformId, state, SZ_SEGMENT.get(),
                    true, leftBlocks, rightBlocks, facing, color, light);
            return;
        }
        final SegmentPlanner.Segment xiamenDirection = XM_DIRECTION.get();
        if (xiamenDirection != null) {
            // 厦门方向段：同样用自己的贴图；没有 push 作用域，所以不走 pop。
            XM_DIRECTION.remove();
            renderOwnPanel(storedMatrixTransformations, platformId, state, xiamenDirection,
                    false, leftBlocks, rightBlocks, facing, color, light);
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
     * 本模组自己画的段：按 {@link SegmentPlanner} 选的段取一张自己的贴图，按 MTR 的 route map
     * 同一套几何（leftBlocks / rightBlocks / sidePadding / topPadding / bottomPadding）画。
     *
     * @param shenzhen {@code true} = 深圳品牌（走 sz 缓存键），{@code false} = 厦门品牌（走 xm 缓存键）
     */
    private void renderOwnPanel(final StoredMatrixTransformations stored, final long platformId,
                                final BlockState state, final SegmentPlanner.Segment segment,
                                final boolean shenzhen, final int leftBlocks, final int rightBlocks,
                                final Direction facing, final int color, final int light) {
        // MTR 对 SIDE_EXTENDED == SINGLE 的方块不画任何贴图面板 —— 保持一致。
        if (IBlock.getStatePropertySafe(state, IBlock.SIDE_EXTENDED) == IBlock.EnumSide.SINGLE) {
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
        // 方向（0/1/2/3）直接进缓存键，不在生成之后再镜像。
        final int arrowDirection = XiamenRouteScope.arrowOf(state);

        final ResourceLocation texture;
        switch (segment) {
            case ROUTE:
                // 吊板：透明底（白底抠掉，露出吊板本体）。
                texture = ShenzhenRouteCache.routeMap(platformId, arrowDirection, aspect, true);
                break;
            case DIRECTION:
                // 方向段：品牌决定用哪张缓存（sz_d… / xm_d…），两款的图不会互相顶。
                texture = shenzhen
                        ? ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, true)
                        : ShenzhenRouteCache.xiamenDirectionArrow(platformId, arrowDirection, aspect, true);
                break;
            case STATION:
            default:
                // 吊板：透明底（本站 / 上下站面板只留文字 / 线路带）。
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
                        matrices.popPose();
                    });
        }

        // 面板下沿那条 1px 色带仍旧交给 MTR（RenderPSDTop#renderAdditional 只画色带，不碰线路图）。
        super.renderAdditional(stored, platformId, state, leftBlocks, rightBlocks, facing, color, light);
    }

    /** 箭头朝左？{@code ARROW_DIRECTION} 的 bit0 = 左、bit1 = 右；都为 0 时按行进方向默认朝右。 */
    private static boolean leftward(final int arrowDirection) {
        return (arrowDirection & 1) != 0 && (arrowDirection & 2) == 0;
    }
}
