// 安全出口标志：单独一块，刷子切换箭头方向（无 / 左 / 右），逻辑与 PSL 下半一致。
package dev.js.mtrheadlight.xiamen.exit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 安全出口标志方块。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code ExitSignBlock.java} 一一对应）：
 * {@code Properties.HORIZONTAL_FACING} → {@link BlockStateProperties#HORIZONTAL_FACING}，
 * {@code IntProperty.of("arrow",0,2)} → {@link IntegerProperty#create}，
 * {@code isTransparent} → {@link #propagatesSkylightDown}。
 *
 * <h2>朝向 / 薄片 / 贴图</h2>
 * <p>模型本体在素材空间是 {@code x 4.5~11.5, y 4~7, z 0~0.5}（正面朝 +Z=南），blockstate 用
 * {@code y:180/270/0/90} 整体转。所以：南向贴北墙 {@code z 0~0.5}、北向 {@code z 15.5~16}、
 * 东向 {@code x 0~0.5}、西向 {@code x 15.5~16} —— {@link #shapeFor} 与模型逐项一致，
 * 框选线 / 碰撞箱随放置面变化。
 *
 * <p>贴图只用 {@code psl_arrow_0/1/2.png}（无 / 左 / 右），模型 {@code xiamen_exit_sign_0/1/2.json}
 * 已经按 arrow 值一一绑定，这里只负责切 {@code arrow} 状态。
 */
public class ExitSignBlock extends Block {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty ARROW = IntegerProperty.create("arrow", 0, 2);

    public ExitSignBlock(final Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH).setValue(ARROW, 0));
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ARROW);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext ctx) {
        final Direction side = ctx.getClickedFace();
        final Direction facing = side.getAxis().isHorizontal()
                ? side
                : ctx.getHorizontalDirection().getOpposite();
        return this.defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter world,
                               final BlockPos pos, final CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockGetter world,
                                        final BlockPos pos, final CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    /** 8 格宽 3 格高的薄片，不挡天空光（Fabric 侧 {@code isTransparent = true}）。 */
    @Override
    public boolean propagatesSkylightDown(final BlockState state, final BlockGetter world,
                                          final BlockPos pos) {
        return true;
    }

    @Override
    public InteractionResult use(final BlockState state, final Level world, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!player.isHolding(mtr.Items.BRUSH.get())) {
            return InteractionResult.PASS;
        }
        if (!world.isClientSide) {
            // 一次右键只进 1 档：0 无 → 1 左 → 2 右 → 0
            final int arrow = (state.getValue(ARROW) + 1) % 3;
            world.setBlock(pos, state.setValue(ARROW, arrow), Block.UPDATE_ALL);
            if (player instanceof final ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable(
                        "message.mtrlte.exit_sign.arrow." + arrow), true);
            }
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    @Override
    public BlockState rotate(final BlockState state, final Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(final BlockState state, final Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    /** 素材本体（模型空间，正面朝 +Z/南）：按朝向整体转 —— 否则框选/碰撞箱永远停在南面。 */
    private static VoxelShape shapeFor(final Direction facing) {
        return switch (facing) {
            case SOUTH -> Block.box(4.5, 4.0, 0.0, 11.5, 7.0, 0.5);
            case NORTH -> Block.box(4.5, 4.0, 15.5, 11.5, 7.0, 16.0);
            case EAST -> Block.box(0.0, 4.0, 4.5, 0.5, 7.0, 11.5);
            default -> Block.box(15.5, 4.0, 4.5, 16.0, 7.0, 11.5);
        };
    }
}
