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

    /**
     * 发车铃：{@code mtrlte:esb_bell}。
     *
     * <h2>为什么自带音频</h2>
     * <p>以前播的是 ANTE（{@code mtrsteamloco:bell}）的音效 —— 没装 ANTE 就完全没声。
     * 现在把那段 bell.ogg（取自 ANTE 的 {@code assets/mtrsteamloco/sounds/bell.ogg}，
     * ANTE 为 MIT 许可）复制成我们自己的 {@code assets/mtrlte/sounds/esb_bell.ogg}，
     * 在 {@code Registries.SOUND_EVENT} 里注册成本模组的条目，按钮永远播这一份。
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
            // 铃在客户端放：按键立刻响，不用等服务端往返。
            // 音频是我们自己打进 jar 的那一份（assets/mtrlte/sounds/esb_bell.ogg，
            // 取自 ANTE 的发车铃），所以装不装 ANTE 都有声。
            world.playSound(player, pos, bell(), SoundCategory.BLOCKS, 1.4F, 1.0F);
        }
        return ActionResult.SUCCESS;
    }

    /** 我们自己的发车铃 {@code mtrlte:esb_bell}（未注册时退回原版音效，绝不静音）。 */
    public static SoundEvent bell() {
        return BELL != null ? BELL : net.minecraft.sound.SoundEvents.BLOCK_NOTE_BLOCK_PLING.value();
    }

    /** 与四份模型一一对应：薄片贴墙侧、贴图朝外。 */
    private static VoxelShape shapeFor(final Direction facing) {
        return switch (facing) {
            case NORTH -> Block.createCuboidShape(5.5, 0.0, 15.8, 10.5, 16.0, 16.0);
            case EAST -> Block.createCuboidShape(0.0, 0.0, 5.5, 0.2, 16.0, 10.5);
            case WEST -> Block.createCuboidShape(15.8, 0.0, 5.5, 16.0, 16.0, 10.5);
            default -> Block.createCuboidShape(5.5, 0.0, 0.0, 10.5, 16.0, 0.2);
        };
    }

    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockView world,
                                        final BlockPos pos, final ShapeContext context) {
        return shapeFor(state.get(FACING));
    }
}
