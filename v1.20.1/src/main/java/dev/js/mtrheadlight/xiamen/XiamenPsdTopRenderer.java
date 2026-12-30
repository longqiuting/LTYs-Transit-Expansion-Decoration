package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.BlockPSDAPGGlassEndBase;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.state.property.Properties;
import dev.js.mtrheadlight.xiamen.XiamenPsdBlocks.TileEntityXiamenPSDTop;
import mtr.render.RenderPSDTop;
import mtr.render.RenderRouteBase;
import mtr.render.StoredMatrixTransformations;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

/** Sliding doors keep their station names. Glass and escape headers share the positional cycle. */
public class XiamenPsdTopRenderer extends RenderPSDTop {
    private SegmentPlanner.Segment segment;
    private MatrixStack local;
    private VertexConsumerProvider buffers;
    private boolean stationScope;

    private XiamenPsdTopRenderer(BlockEntityRenderDispatcher dispatcher) {
        super(dispatcher);
    }

    // RenderRouteBase.render is final. Its erased entry point accepts TileEntityRouteBase,
    // the common base of LTED's and MTR's headers. Only use it for the synchronous callbacks.
    @SuppressWarnings("unchecked")
    static BlockEntityRenderer<TileEntityXiamenPSDTop> create(BlockEntityRenderDispatcher dispatcher) {
        XiamenPsdTopRenderer renderer = new XiamenPsdTopRenderer(dispatcher);
        BlockEntityRenderer<TileEntityXiamenPSDTop> mtr =
                (BlockEntityRenderer<TileEntityXiamenPSDTop>) (Object) renderer;
        return (entity, delta, matrices, consumers, light, overlay) -> {
            if (entity.isRemoved() || entity.getWorld() == null) return;
            BlockState live = entity.getWorld().getBlockState(entity.getPos());
            if (!(live.getBlock() instanceof XiamenPsdBlocks.Top)
                    || !live.isOf(entity.getCachedState().getBlock())) return;
            // RenderPSDTop submits a diagonal filler and a diagonal colour strip in two
            // different callbacks. A right-angle return owns the entire end fascia.
            if (live.get(BlockPSDTop.AIR_LEFT) || live.get(BlockPSDTop.AIR_RIGHT)) {
                CornerRenderer.header(entity, live, matrices, consumers, light);
                return;
            }
            if (entity.getWorld().getBlockState(entity.getPos().down()).getBlock() instanceof XiamenPsdBlocks.Glass) {
                CornerRenderer.panelHeader(entity,live,matrices,consumers,light);
                return;
            }
            if (XiamenObjects.lineOf(live.getBlock()) == XiamenLine.FZ) {
                FuzhouPanels.render(entity, live, matrices, consumers, light);
                return;
            }
            // The local renderer draws the stripe and checks for an end panel below this header.
            CornerRenderer.header(entity, live, matrices, consumers, light);
            renderer.local = matrices;
            renderer.buffers = consumers;
            try {
                mtr.render(entity, delta, matrices, consumers, light, overlay);
                if (isShenzhen(live)) ShenzhenDoorPanel.render(entity, live, matrices, consumers);
            } finally {
                if (renderer.stationScope) XiamenRouteScope.pop();
                renderer.stationScope = false;
                renderer.segment = null;
                renderer.local = null;
                renderer.buffers = null;
            }
        };
    }

    /** 这一格是不是深圳版本的门（由方块实例上的线路品牌决定，白名单式，不做字符串猜测）。 */
    private static boolean isShenzhen(final BlockState state) {
        return state != null && "shenzhen".equals(XiamenObjects.lineOf(state.getBlock()).brand);
    }

    /**
     * 这一块吊板属于哪一段；{@code null} = 不画（MTR 对「端部玻璃上方的吊板」就是留空）。
     *
     * <p>{@code pos} 是 MTR 传进来的<b>整段最左/最前那一格</b>（{@code RenderRouteBase#render}
     * 用 {@code pos.offset(facing.rotateYCounterclockwise(), leftBlocks)} 调本方法），所以一次判定就是整段的面板
     * —— 和 MTR 的贴图宽度（整段共一张）对齐。</p>
     */
    private SegmentPlanner.Segment segmentOf(final BlockView world, final BlockPos pos,
                                                    final BlockState state) {
        if (!(state.getBlock() instanceof XiamenPsdBlocks.Top)) return null;
        // MTR 的几何规则（与品牌无关）：不固定的吊板压在端部玻璃上时不画面板。
        final BlockPSDTop.EnumPersistent persistent =
                IBlock.getStatePropertySafe(state, BlockPSDTop.PERSISTENT);
        if (persistent == BlockPSDTop.EnumPersistent.NONE
                && world.getBlockState(pos.down()).getBlock() instanceof BlockPSDAPGGlassEndBase) {
            return null;
        }
        if (persistent == BlockPSDTop.EnumPersistent.BLANK) return null;
        if (persistent == BlockPSDTop.EnumPersistent.ROUTE) return null;
        if (persistent == BlockPSDTop.EnumPersistent.ARROW || isAboveDoor(world, pos)) return SegmentPlanner.Segment.STATION;
        return null;
    }

    /**
     * 这块吊板是不是压在门洞上。
     *
     * <p><b>不再只看 {@code pos.down()} 一格</b>：吊板在 {@code y+2}，门扇占 {@code y+0 / y+1}
     * 两格，理论上 {@code pos.down()} 就是门的上半格 —— 但 APG（半高）那一支的玻璃比门矮，
     * 有时候吊板下面先是一格空气、再往下才是门；旧写法在这种堆法下永远判不出门洞，
     * 于是「站名」段掉回循环里。
     *
     * <p>现在的规则：<b>向下 1~3 格内只要有一格是屏蔽门（任意半格 / 任意品牌）就算门洞</b>。
     * 一旦遇到「不属于屏蔽门族」的方块（空气以外的普通方块、地面）就停 —— 免得穿楼层误判。</p>
     */
    private static boolean isAboveDoor(final BlockView world, final BlockPos pos) {
        BlockPos cursor = pos;
        for (int i = 0; i < 3; i++) {
            cursor = cursor.down();
            final BlockState below = world.getBlockState(cursor);
            final net.minecraft.block.Block block = below.getBlock();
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

    @Override
    protected RenderRouteBase.RenderType getRenderType(final BlockView world, final BlockPos pos,
                                                       final BlockState state) {
        segment = segmentOf(world, pos, state);
        if (segment != SegmentPlanner.Segment.STATION || isShenzhen(state)) {
            return RenderRouteBase.RenderType.NONE;
        }
        XiamenRouteScope.push(true);
        stationScope = true;
        XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
        XiamenRouteScope.kind("top");
        XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
        return RenderRouteBase.RenderType.STATION_NAME;
    }

    @Override
    protected void renderAdditional(StoredMatrixTransformations stored, long platformId, BlockState state,
                                    int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
        if (!(state.getBlock() instanceof XiamenPsdBlocks.Top)) return;
        // The local fascia owns the stripe. Do not queue another MTR strip over it.
        if (segment == null || stationScope) return;
        final float width = (float) (leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0f;
        final float height = 1.0f - this.topPadding - this.bottomPadding;
        if (width <= 0 || height <= 0) return;
        final float aspect = width / height;
        // 方向（0/1/2/3）直接进缓存键，不在生成之后再镜像。
        final int arrowDirection = XiamenRouteScope.arrowOf(state);

        final Identifier texture = ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, true);
        if (texture == null) return;

        // The front of the casing lies 2/16 from the centre, toward the track.
        // Use the block-local pose supplied by Fabric, without another world translation.
        Direction track = state.get(Properties.HORIZONTAL_FACING);
        Direction right = track.rotateYClockwise();
        float cx = .5f + track.getOffsetX() * (2f / 16 - 1f / 128);
        float cz = .5f + track.getOffsetZ() * (2f / 16 - 1f / 128);
        float x0 = leftBlocks == 0 ? sidePadding : 0;
        float x1 = rightBlocks == 0 ? 1 - sidePadding : 1;
        float u0 = (leftBlocks + x0 - sidePadding) / width;
        float u1 = (leftBlocks + x1 - sidePadding) / width;
        float y0 = bottomPadding + getAdditionalOffset(state);
        float y1 = y0 + height;
        float ax = cx + right.getOffsetX() * (x0 - .5f);
        float az = cz + right.getOffsetZ() * (x0 - .5f);
        float bx = cx + right.getOffsetX() * (x1 - .5f);
        float bz = cz + right.getOffsetZ() * (x1 - .5f);
        VertexConsumer out = buffers.getBuffer(RenderLayer.getEntityCutoutNoCull(texture));
        MatrixStack.Entry pose = local.peek();
        vertex(out, pose, ax, y0, az, u0, 1, facing, light);
        vertex(out, pose, bx, y0, bz, u1, 1, facing, light);
        vertex(out, pose, bx, y1, bz, u1, 0, facing, light);
        vertex(out, pose, ax, y1, az, u0, 0, facing, light);
    }

    private static void vertex(VertexConsumer out, MatrixStack.Entry pose, float x, float y, float z,
                               float u, float v, Direction normal, int light) {
        out.vertex(pose.getPositionMatrix(), x, y, z).color(255, 255, 255, 255)
                .texture(u, v).overlay(OverlayTexture.DEFAULT_UV).light(light)
                .normal(pose.getNormalMatrix(), normal.getOffsetX(), 0, normal.getOffsetZ()).next();
    }
}
