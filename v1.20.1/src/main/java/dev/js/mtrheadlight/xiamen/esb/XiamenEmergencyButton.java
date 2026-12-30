// 厦门地铁紧急停车按钮：贴墙一格薄片，右键对半径内的列车下 YMTR 的紧急停车调度。
package dev.js.mtrheadlight.xiamen.esb;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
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
 * <p>一格高的贴墙薄片。右键由<b>服务端</b>按 PSL 同一套逻辑把按钮绑到一个 MTR 站台
 * （{@code getClosePlatformId} / {@code getPlatformByPos}），只对「途经本站台」的列车
 * （path 里含本站台轨道）下 YMTR(MTR 3.6.7) 的 {@code TrainDispatchAction.EMERGENCY_STOP}，
 * 并在本站台每一块紧急按钮的位置每 3 秒循环播一次本模组的报警音（{@code mtrlte:esb_bell}）；
 * 再次右键对同一批列车下 {@code RESUME}。
 *
 * <p><b>绑定到同一站台的所有按钮共用一个状态</b>（状态按「维度 + 站台 id」存在
 * {@code XiamenEsbState} 里，随存档落盘），所以按任意一块 = 按整个站台的控制盘，
 * 再按任意一块就放行该站台扣住的车；同站别的站台不受影响。退出重进存档后报警音继续响、
 * 再点仍然能放行。逻辑都在 {@link XiamenEsbDispatch}，客户端只负责不让手臂摆动。
 */
public class XiamenEmergencyButton extends HorizontalFacingBlock {

    public static final DirectionProperty FACING = HorizontalFacingBlock.FACING;

    /**
     * 报警音：{@code mtrlte:esb_bell}（3 秒循环的两种音高交替警报）。
     *
     * <h2>为什么自带音频</h2>
     * <p>以前播的是 ANTE（{@code mtrsteamloco:bell}）的发车铃 —— 没装 ANTE 就完全没声，而且发车铃
     * 不是紧急停车的警报声。现在这份 {@code assets/mtrlte/sounds/esb_bell.ogg} 是本模组自己合成的
     * 警报音（960 Hz / 720 Hz 交替，每段 0.25 秒，3 秒一圈），在 {@code Registries.SOUND_EVENT} 里
     * 注册成本模组的条目，按钮状态期间循环播这一份。音效 id 保持不变，老引用不会断。
     *
     * <p>三处必须同时对上：音频文件 {@code assets/mtrlte/sounds/esb_bell.ogg}、
     * {@code assets/mtrlte/sounds.json} 里的 {@code esb_bell}、这里的注册。
     */
    public static final Identifier BELL_ID = new Identifier("mtrlte", "esb_bell");

    /** 注册好的铃（{@link #registerSound()} 之后非 null）。 */
    public static SoundEvent BELL;

    private static boolean soundRegistered;

    /** 注册音效事件（两端都要跑，幂等）。由 {@code XiamenEsbObjects#register()} 调用。 */
    public static void registerSound() {
        if (soundRegistered) {
            return;
        }
        soundRegistered = true;
        BELL = net.minecraft.registry.Registry.register(Registries.SOUND_EVENT, BELL_ID,
                SoundEvent.of(BELL_ID));
    }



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
        // 贴玩家正对着的那面方块：优先用点击到的侧面；点上下时退回玩家朝向的反面
        final Direction side = ctx.getSide();
        final Direction facing = side.getAxis().isHorizontal()
                ? side
                : ctx.getHorizontalPlayerFacing().getOpposite();
        return this.getDefaultState().with(FACING, facing);
    }

    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world,
                                      final BlockPos pos, final ShapeContext context) {
        return shapeFor(state.get(FACING));
    }

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            // 客户端只负责「不摆臂」：声音和扣车都由服务端做，保证附近所有玩家都听得到。
            return ActionResult.SUCCESS;
        }
        if (world instanceof ServerWorld serverWorld && player instanceof ServerPlayerEntity serverPlayer) {
            XiamenEsbDispatch.toggle(serverPlayer, serverWorld, pos);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    public void onBreak(final World world, final BlockPos pos, final BlockState state, final PlayerEntity player) {
        if (!world.isClient && world instanceof ServerWorld serverWorld) {
            XiamenEsbDispatch.onBlockRemoved(serverWorld, pos,
                    player instanceof ServerPlayerEntity serverPlayer ? serverPlayer : null);
        }
        super.onBreak(world, pos, state, player);
    }

    /** 我们自己的发车铃 {@code mtrlte:esb_bell}（未注册时退回原版音效，绝不静音）。 */
    public static SoundEvent bell() {
        return BELL != null ? BELL : net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
    }

    /** 与四份模型一一对应：薄片贴墙侧、贴图朝外。 */
    private static VoxelShape shapeFor(final Direction facing) {
        return switch (facing) {
            case NORTH -> Block.createCuboidShape(5.5, 0.0, 15.12, 10.5, 16.0, 16.0);
            case EAST -> Block.createCuboidShape(0.0, 0.0, 5.5, 0.88, 16.0, 10.5);
            case WEST -> Block.createCuboidShape(15.12, 0.0, 5.5, 16.0, 16.0, 10.5);
            default -> Block.createCuboidShape(5.5, 0.0, 0.0, 10.5, 16.0, 0.88);
        };
    }

    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockView world,
                                        final BlockPos pos, final ShapeContext context) {
        return shapeFor(state.get(FACING));
    }
}
