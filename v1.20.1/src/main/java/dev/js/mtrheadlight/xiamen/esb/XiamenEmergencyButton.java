// 厦门地铁紧急停车按钮：贴墙一格薄片，右键播 ANTE 的发车铃（下一步接 YMTR 的扣车接口）。
package dev.js.mtrheadlight.xiamen.esb;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 厦门地铁紧急停车按钮（ESB）。
 *
 * <p>一格高的贴墙薄片；右键先只<b>播放发车铃</b>（ANTE 的 {@code mtrsteamloco:bell}），
 * 真正的扣车功能等 YMTR 给接口再接进来。
 */
public class XiamenEmergencyButton extends HorizontalFacingBlock {

    public static final DirectionProperty FACING = HorizontalFacingBlock.FACING;

    /** 素材图压缩成 1:2（64×128），所以薄片做成半格宽 × 一格高，比例才对。 */
    private static final float[] PLATE = {5.5F, 0.0F, 0.0F, 10.5F, 16.0F, 0.2F};

    public XiamenEmergencyButton(final AbstractBlock.Settings settings) {
        super(settings);
        this.setDefaultState(this.stateManager.getDefaultState().with(FACING, Direction.NORTH));
    }

    @Override
    protected void appendProperties(final StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getPlacementState(final ItemPlacementContext ctx) {
        // 只能贴在竖直面上：点方块顶/底不放（否则会立在方块顶上、悬空）
        final Direction side = ctx.getSide();
        if (!side.getAxis().isHorizontal()) {
            return null;
        }
        return this.getDefaultState().with(FACING, side);
    }

    /** 背后必须是完整方块面，贴不住就不让放（不会浮空）。 */
    @Override
    public boolean canPlaceAt(final BlockState state, final net.minecraft.world.WorldView world,
                              final BlockPos pos) {
        final Direction facing = state.get(FACING);
        final BlockPos support = pos.offset(facing.getOpposite());
        return world.getBlockState(support).isSideSolidFullSquare(world, support, facing);
    }

    /** 背后的方块被拆掉时自己也掉。 */
    @Override
    public void neighborUpdate(final BlockState state, final World world, final BlockPos pos,
                               final Block sourceBlock, final BlockPos sourcePos, final boolean notify) {
        if (!world.isClient && !this.canPlaceAt(state, world, pos)) {
            world.breakBlock(pos, true);
        }
    }

    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world,
                                      final BlockPos pos, final ShapeContext context) {
        return rotated(PLATE, state.get(FACING));
    }

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            // 铃在客户端放：按键立刻响，不用等服务端往返
            final SoundEvent bell = Registries.SOUND_EVENT.get(new Identifier("mtrsteamloco", "bell"));
            if (bell != null) {
                world.playSound(player, pos, bell, SoundCategory.BLOCKS, 1.4F, 1.0F);
            }
        }
        return ActionResult.SUCCESS;
    }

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
        return Block.createCuboidShape(x1, y1, z1, x2, y2, z2);
    }
}
