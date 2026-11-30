// 厦门地铁紧急停车按钮：贴墙一格薄片，右键播 ANTE 的发车铃（下一步接 YMTR 的扣车接口）。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.forge.platform.Reg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 厦门地铁紧急停车按钮（ESB）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code XiamenEmergencyButton.java} 一一对应）：
 * {@code HorizontalFacingBlock} → {@link HorizontalDirectionalBlock}，
 * {@code getOutlineShape / getCollisionShape} → {@link #getShape} / {@link #getCollisionShape}，
 * {@code ItemPlacementContext} → {@link BlockPlaceContext}，{@code World} → {@link Level}。
 *
 * <p>一格高的贴墙薄片；右键先只<b>播放发车铃</b>（ANTE 的 {@code mtrsteamloco:bell}），
 * 真正的扣车功能等 YMTR 给接口再接进来。
 *
 * <h2>朝向与薄片位置（与 blockstate / 四份预摆模型严格一致）</h2>
 * <p>模型正面朝 +Z（南）：{@code facing=south} 时薄片在 {@code z 0~0.2}（贴方块的北墙一侧），
 * {@code facing=north} 时整块模型绕 y 转 180°（{@code z 15.8~16}），东西同理 {@code x 0~0.2 / 15.8~16}。
 * 这里的 {@link #shapeFor} 与 {@code models/block/xiamen_emergency_button_*.json} 的元素坐标逐项对应，
 * 框选（outline）与碰撞箱共用同一个形状 —— 随放置面变化，不会永远停在南面。
 */
public class XiamenEmergencyButton extends HorizontalDirectionalBlock {

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    /**
     * 发车铃 {@code mtrlte:esb_bell}：音频取自 ANTE 的
     * {@code assets/mtrsteamloco/sounds/bell.ogg}（MIT），复制成我们自己的
     * {@code assets/mtrlte/sounds/esb_bell.ogg} 并注册成自己的 SoundEvent，
     * 所以没装 ANTE 也有声（以前播 {@code mtrsteamloco:bell}，没装就静音）。
     */
    public static final ResourceLocation BELL_ID = new ResourceLocation("mtrlte", "esb_bell");

    /** 注册好的铃（{@link #registerSound()} 之后非 null）。 */
    public static SoundEvent BELL;

    private static boolean soundRegistered;

    /** 注册音效事件（两端都跑，幂等），由 {@code XiamenEsbObjects#register()} 调用。 */
    public static void registerSound() {
        if (soundRegistered) {
            return;
        }
        soundRegistered = true;
        BELL = Reg.sound(BELL_ID);
    }

    public XiamenEmergencyButton(final Properties settings) {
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
        // 贴玩家正对着的那面方块：优先用点击到的侧面；点上下时退回玩家朝向的反面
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

    /** 薄片不是满方块：不让它挡住上方天空光（与 Fabric 侧 {@code isTransparent} 等价）。 */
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
        if (world.isClientSide) {
            // 铃在客户端放：按键立刻响，不用等服务端往返。
            // 音频是我们自己打进 jar 的那一份（assets/mtrlte/sounds/esb_bell.ogg，
            // 取自 ANTE 的发车铃），装不装 ANTE 都有声。
            world.playSound(player, pos, bell(), SoundSource.BLOCKS, 1.4F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    /** 我们自己的发车铃 {@code mtrlte:esb_bell}（未注册时退回原版音效，绝不静音）。 */
    public static SoundEvent bell() {
        return BELL != null ? BELL : net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value();
    }

    /** 与四份模型一一对应：薄片贴墙侧、贴图朝外（坐标逐项对齐 block 模型元素）。 */
    private static VoxelShape shapeFor(final Direction facing) {
        return switch (facing) {
            case NORTH -> Block.box(5.5, 0.0, 15.8, 10.5, 16.0, 16.0);
            case EAST -> Block.box(0.0, 0.0, 5.5, 0.2, 16.0, 10.5);
            case WEST -> Block.box(15.8, 0.0, 5.5, 16.0, 16.0, 10.5);
            default -> Block.box(5.5, 0.0, 0.0, 10.5, 16.0, 0.2);
        };
    }
}
