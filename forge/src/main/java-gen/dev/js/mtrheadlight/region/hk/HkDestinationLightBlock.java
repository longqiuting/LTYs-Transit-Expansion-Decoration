// 港铁终点站指示灯：贴在屏蔽门上方的一条灯带（整格一段，平铺成一条）。
package dev.js.mtrheadlight.region.hk;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 港铁终点站指示灯（屏蔽门顶上那条 LED）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code HkDestinationLightBlock.java} 一一对应）：
 * {@code HorizontalFacingBlock} → {@link HorizontalDirectionalBlock}，
 * {@code BlockEntityProvider} → {@link EntityBlock}，{@code appendProperties} → {@code createBlockStateDefinition}，
 * {@code getPlacementState} → {@code getStateForPlacement}（{@code getHorizontalPlayerFacing} →
 * {@code getHorizontalDirection().getOpposite()}），{@code getOutlineShape/getCollisionShape} → {@code getShape}。
 *
 * <h2>为什么是「一个方块平铺」</h2>
 * 模型本身只有一格宽（0.2–15.8、y14–16、z0–2），需要多长就放多少段，顶边自然连成一条。
 *
 * <h2>为什么没有发光 / 颜色属性</h2>
 * 颜色取决于「这个站台正在进站的车开往哪个终点站」，那是<b>纯客户端</b>信息（MTR 的列车
 * 只在客户端模拟，服务端没有）。所以方块本体只是一条深色灯体，亮起来的那层彩色由 BER 画。
 */
public class HkDestinationLightBlock extends HorizontalDirectionalBlock implements EntityBlock {

    /** 灯体包围盒（模型空间 1/16 格）：{@code {minX, minY, minZ, maxX, maxY, maxZ}}，朝北那面。 */
    private static final float[] SHAPE = {0.2F, 14.0F, 0.0F, 15.8F, 16.0F, 2.0F};

    public HkDestinationLightBlock(final BlockBehaviour.Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext ctx) {
        // 面朝玩家（玩家看的那一面就是灯带贴的那面），和贴墙标识同一个约定
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        return rotated(SHAPE, state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockGetter level,
                                        final BlockPos pos, final CollisionContext context) {
        return Shapes.empty();
    }

    /**
     * 必须显式返回 {@code MODEL}：带方块实体的方块默认由 BER 画整块（INVISIBLE），
     * 那样深色灯体会整块不渲染，只剩 BER 那一层。
     */
    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new HkDestinationLightBlockEntity(pos, state);
    }

    /** 把「朝北」的盒子按朝向转过去。 */
    private static VoxelShape rotated(final float[] b, final Direction facing) {
        double x1 = b[0], y1 = b[1], z1 = b[2], x2 = b[3], y2 = b[4], z2 = b[5];
        final int turns = switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
        for (int i = 0; i < turns; i++) {
            final double nx1 = 16.0D - z2;
            final double nx2 = 16.0D - z1;
            z1 = x1;
            z2 = x2;
            x1 = nx1;
            x2 = nx2;
        }
        return Block.box(x1, y1, z1, x2, y2, z2);
    }
}
