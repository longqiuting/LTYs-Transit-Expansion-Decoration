// 厦门地铁屏蔽门 PSL：上下两格一体；刷子上半切开关机、下半切安全出口箭头；右键开控制面板。
package dev.js.mtrheadlight.xiamen.psl;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 厦门地铁屏蔽门 PSL（就地控制盘）。
 *
 * <h2>交互</h2>
 * <ul>
 *   <li><b>刷子 + 上半</b>：切换开关机（关机 = 整盘熄灭）；</li>
 *   <li><b>刷子 + 下半</b>：切换安全出口箭头（无 / 左 / 右）；</li>
 *   <li><b>普通右键</b>：打开控制面板（隔离/复位 + 开关整个站台的门）。</li>
 * </ul>
 */
public class PslBlock extends HorizontalFacingBlock implements BlockEntityProvider {

    public static final DirectionProperty FACING = HorizontalFacingBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = Properties.DOUBLE_BLOCK_HALF;
    /** 开关机：关机时面板整块熄灭。 */
    public static final BooleanProperty POWER = BooleanProperty.of("power");
    /** 安全出口箭头：0 = 无，1 = 左，2 = 右。 */
    public static final IntProperty ARROW = IntProperty.of("arrow", 0, 2);

    private static final float[] SHAPE = {2.0F, 0.0F, 0.0F, 14.0F, 16.0F, 8.0F};

    public PslBlock(final AbstractBlock.Settings settings) {
        super(settings);
        this.setDefaultState(this.stateManager.getDefaultState()
                .with(FACING, Direction.NORTH).with(HALF, DoubleBlockHalf.LOWER)
                .with(POWER, true).with(ARROW, 0));
    }

    @Override
    public <T extends net.minecraft.block.entity.BlockEntity> net.minecraft.block.entity.BlockEntityTicker<T> getTicker(
            final net.minecraft.world.World world, final BlockState state,
            final net.minecraft.block.entity.BlockEntityType<T> type) {
        if (world.isClient) {
            return null;
        }
        return (w, p0, st, be) -> {
            if (be instanceof final PslBlockEntity psl) {
                PslBlockEntity.tick(w, p0, st, psl);
            }
        };
    }

    @Override
    protected void appendProperties(final StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, POWER, ARROW);
    }

    @Nullable
    @Override
    public BlockState getPlacementState(final ItemPlacementContext ctx) {
        return this.getDefaultState()
                .with(FACING, ctx.getHorizontalPlayerFacing().getOpposite())
                .with(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void onPlaced(final World world, final BlockPos pos, final BlockState state,
                         final LivingEntity placer, final ItemStack stack) {
        world.setBlockState(pos.up(), state.with(HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
        if (!world.isClient && world.getBlockEntity(pos.up()) instanceof final PslBlockEntity psl) {
            psl.bindPlatform(world, pos);
        }
    }

    @Override
    public void onStateReplaced(final BlockState state, final World world, final BlockPos pos,
                                final BlockState newState, final boolean moved) {
        if (!state.isOf(newState.getBlock()) && state.contains(HALF)) {
            final BlockPos other = state.get(HALF) == DoubleBlockHalf.UPPER ? pos.down() : pos.up();
            if (world.getBlockState(other).isOf(this)) {
                world.setBlockState(other, net.minecraft.block.Blocks.AIR.getDefaultState(), Block.NOTIFY_ALL);
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world,
                                      final BlockPos pos, final ShapeContext context) {
        return rotated(SHAPE, state.get(FACING));
    }

    @Override
    public BlockRenderType getRenderType(final BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new PslBlockEntity(pos, state);
    }

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        final boolean upper = state.get(HALF) == DoubleBlockHalf.UPPER;
        final BlockPos upperPos = upper ? pos : pos.up();

        // 刷子：上半切开关机，下半切安全出口箭头
        if (player.isHolding(mtr.Items.BRUSH.get())) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }
            final BlockState upperState = world.getBlockState(upperPos);
            if (upper) {
                final boolean power = !upperState.get(POWER);
                setBoth(world, upperPos, upperState.with(POWER, power));
                player.sendMessage(Text.translatable(power
                        ? "message.mtrlte.psl.power_on" : "message.mtrlte.psl.power_off"), true);
            } else {
                final int arrow = (upperState.get(ARROW) + 1) % 3;
                setBoth(world, upperPos, upperState.with(ARROW, arrow));
                player.sendMessage(Text.translatable("message.mtrlte.psl.arrow." + arrow), true);
            }
            return ActionResult.SUCCESS;
        }

        if (!state.get(POWER)) {
            if (!world.isClient) {
                player.sendMessage(Text.translatable("message.mtrlte.psl.powered_off"), true);
            }
            return ActionResult.SUCCESS;
        }
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (player instanceof final ServerPlayerEntity serverPlayer) {
            PslNet.open(serverPlayer, upperPos);
        }
        return ActionResult.SUCCESS;
    }

    /** 上下两格同时写状态（外壳 / 面板一起变）。 */
    public static void setBoth(final World world, final BlockPos upperPos, final BlockState state) {
        world.setBlockState(upperPos, state.with(HALF, DoubleBlockHalf.UPPER), Block.NOTIFY_ALL);
        world.setBlockState(upperPos.down(), state.with(HALF, DoubleBlockHalf.LOWER), Block.NOTIFY_ALL);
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
