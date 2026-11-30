// 厦门地铁屏蔽门 PSL：上下两格一体；刷子上半切开关机、下半切安全出口箭头；右键开控制面板。
package dev.js.mtrheadlight.xiamen.psl;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 厦门地铁屏蔽门 PSL（就地控制盘）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslBlock.java} 一一对应）：
 * {@code BlockEntityProvider} → {@link EntityBlock}（{@code createBlockEntity} →
 * {@link #newBlockEntity}），{@code getOutlineShape} → {@link #getShape}，
 * {@code getRenderType} → {@link #getRenderShape}，{@code onPlaced} → {@link #setPlacedBy}，
 * {@code onStateReplaced} → {@link #onRemove}。
 *
 * <h2>交互（语义与 Fabric 完全一致）</h2>
 * <ul>
 *   <li><b>刷子 + 上半</b>：切换开关机（关机 = 整盘熄灭）；</li>
 *   <li><b>刷子 + 下半</b>：切换安全出口箭头 —— <b>4 档</b> 0 无 / 1 左 / 2 右 / 3 两端，
 *       一次右键只进 1 档（{@code (arrow + 1) % 4}），与 blockstate 的
 *       {@code psl_bottom_0..3} 一一对应；</li>
 *   <li><b>普通右键</b>：打开控制面板（隔离/复位 + 开关整个站台的门）。</li>
 * </ul>
 */
public class PslBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    /** 开关机：关机时面板整块熄灭。 */
    public static final BooleanProperty POWER = BooleanProperty.create("power");
    /** 安全出口箭头：0 = 无，1 = 左，2 = 右，3 = 两端。 */
    public static final IntegerProperty ARROW = IntegerProperty.create("arrow", 0, 3);

    public PslBlock(final Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER)
                .setValue(POWER, true).setValue(ARROW, 0));
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(final Level world, final BlockState state,
                                                                 final BlockEntityType<T> type) {
        if (world.isClientSide) {
            return null;
        }
        return (w, p0, st, be) -> {
            if (be instanceof final PslBlockEntity psl) {
                PslBlockEntity.tick(w, p0, st, psl);
            }
        };
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF, POWER, ARROW);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext ctx) {
        final BlockPos pos = ctx.getClickedPos();
        final Level world = ctx.getLevel();
        if (pos.getY() >= world.getMaxBuildHeight() - 1) {
            return null;
        }
        if (!world.getBlockState(pos.above()).canBeReplaced(ctx)) {
            return null;
        }
        return this.defaultBlockState()
                .setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void setPlacedBy(final Level world, final BlockPos pos, final BlockState state,
                            final LivingEntity placer, final ItemStack stack) {
        world.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        if (!world.isClientSide && world.getBlockEntity(pos.above()) instanceof final PslBlockEntity psl) {
            psl.bindPlatform(world, pos);
        }
    }

    @Override
    public void onRemove(final BlockState state, final Level world, final BlockPos pos,
                         final BlockState newState, final boolean moved) {
        if (!state.is(newState.getBlock()) && state.hasProperty(HALF)) {
            final BlockPos other = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
            if (world.getBlockState(other).is(this)) {
                world.setBlock(other, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_ALL);
            }
        }
        super.onRemove(state, world, pos, newState, moved);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter world,
                               final BlockPos pos, final CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new PslBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(final BlockState state, final Level world, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        final boolean upper = state.getValue(HALF) == DoubleBlockHalf.UPPER;
        final BlockPos upperPos = upper ? pos : pos.above();

        // 刷子：上半切开关机，下半切安全出口箭头
        if (player.isHolding(mtr.Items.BRUSH.get())) {
            if (world.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            final BlockState upperState = world.getBlockState(upperPos);
            if (upper) {
                final boolean power = !upperState.getValue(POWER);
                setBoth(world, upperPos, upperState.setValue(POWER, power));
                player.displayClientMessage(Component.translatable(power
                        ? "message.mtrlte.psl.power_on" : "message.mtrlte.psl.power_off"), true);
            } else {
                // 4 档：0 无 → 1 左 → 2 右 → 3 两端 → 0，一次右键只进 1 档
                final int arrow = (upperState.getValue(ARROW) + 1) % 4;
                setBoth(world, upperPos, upperState.setValue(ARROW, arrow));
                player.displayClientMessage(Component.translatable(
                        "message.mtrlte.psl.arrow." + arrow), true);
            }
            return InteractionResult.SUCCESS;
        }

        if (!state.getValue(POWER)) {
            if (!world.isClientSide) {
                player.displayClientMessage(Component.translatable("message.mtrlte.psl.powered_off"), true);
            }
            return InteractionResult.SUCCESS;
        }
        if (world.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof final ServerPlayer serverPlayer) {
            PslNet.open(serverPlayer, upperPos);
        }
        return InteractionResult.SUCCESS;
    }

    /** 上下两格同时写状态（外壳 / 面板一起变）。 */
    public static void setBoth(final Level world, final BlockPos upperPos, final BlockState state) {
        world.setBlock(upperPos, state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        world.setBlock(upperPos.below(), state.setValue(HALF, DoubleBlockHalf.LOWER), Block.UPDATE_ALL);
    }

    /** 与 blockstate 的 y 旋转一致（north=180 / east=270 / south=0 / west=90）。 */
    private static VoxelShape shapeFor(final Direction facing) {
        return switch (facing) {
            case SOUTH -> Block.box(2.0, 0.0, 0.0, 14.0, 16.0, 8.5);
            case NORTH -> Block.box(2.0, 0.0, 7.5, 14.0, 16.0, 16.0);
            case EAST -> Block.box(0.0, 0.0, 2.0, 8.5, 16.0, 14.0);
            default -> Block.box(7.5, 0.0, 2.0, 16.0, 16.0, 14.0);
        };
    }
}
