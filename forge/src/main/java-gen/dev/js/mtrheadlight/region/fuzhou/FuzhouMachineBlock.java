// 福州地铁售票机：一个方块 id + HALF（下/上两段），几何走运行时网格。
package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.machine.MachineConfigNet;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.xiamen.machine.FangsuTicketUi;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * {@code mtrlte:fuzhou_ticket_machine} —— 福州地铁售票机。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code FuzhouMachineBlock.java} 一一对应）：
 * {@code BlockWithEntity} → {@code Block implements EntityBlock}，
 * {@code appendProperties} → {@code createBlockStateDefinition}，
 * {@code getOutlineShape/getCollisionShape} → {@code getShape}，
 * {@code getPlacementState} → {@code getStateForPlacement}，
 * {@code onPlaced} → {@code setPlacedBy}，{@code getPickStack} → {@code getCloneItemStack}，
 * {@code onUse} → {@code use}，{@code onStateReplaced} → {@code onRemove}，
 * {@code appendTooltip} → {@code appendHoverText}。
 *
 * <h2>一个 id + HALF（跟厦门售票机同一套做法）</h2>
 * <p>不是一个 id 上下两块、也不是两个物品：和 {@code mtrlte:ticket_machine_xiamen} 一样，
 * 一个方块 id 带 {@code FACING} + {@code HALF}，放置时自动补上上半段、拆任一半两段一起掉，
 * 所以创造页签里只有<b>一个</b>物品。
 *
 * <h2>为什么整台走 BER</h2>
 * <p>素材是 Blockbench 自由格式（元素 / UV / 旋转不在原版方块模型的能力范围内），烘焙模型吃不下，
 * 所以方块本身没有模型几何，由 {@link FuzhouMachineRenderer} 按 {@code HALF} 选
 * {@code fuzhou_machine_bottom} / {@code fuzhou_machine_top} 在运行时画。
 */
public final class FuzhouMachineBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    private static final float[] FALLBACK_BOX = {0.0F, 0.0F, 0.0F, 16.0F, 16.0F, 16.0F};

    private final VoxelShape[] lowerShapes = new VoxelShape[4];
    private final VoxelShape[] upperShapes = new VoxelShape[4];

    public FuzhouMachineBlock(final BlockBehaviour.Properties settings) {
        super(settings);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(HALF, DoubleBlockHalf.LOWER));

        final float[] lower = boxOf("fuzhou_machine_bottom", 0.0F);
        final float[] upper = boxOf("fuzhou_machine_top", 0.0F);
        for (int i = 0; i < 4; i++) {
            this.lowerShapes[i] = rotatedBox(lower, i);
            this.upperShapes[i] = rotatedBox(upper, i);
        }
    }

    private static float[] boxOf(final String rawModel, final float dy) {
        final float[] b = RawModelJson.bounds(RawModelJson.id(rawModel));
        if (b == null) {
            return FALLBACK_BOX;
        }
        return new float[]{b[0], b[1] + dy, b[2], b[3], b[4] + dy, b[5]};
    }

    /** 上段才有交互（配置面板）。 */
    public static boolean isUpper(final BlockState state) {
        return state.hasProperty(HALF) && state.getValue(HALF) == DoubleBlockHalf.UPPER;
    }

    /** 该半段用哪份原始模型（渲染器用）。 */
    public String rawModel(final BlockState state) {
        return isUpper(state) ? "fuzhou_machine_top" : "fuzhou_machine_bottom";
    }

    /** 该半段的 color 组模型（渲染器用）。 */
    public String colorModel(final BlockState state) {
        return isUpper(state) ? "fuzhou_machine_top_color" : "fuzhou_machine_bottom_color";
    }

    /** 方块本身没有烘焙模型：全部几何由 BER 画。 */
    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected void createBlockStateDefinition(final StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(final BlockPlaceContext ctx) {
        return this.defaultBlockState()
                .setValue(FACING, ctx.getHorizontalDirection().getOpposite())
                .setValue(HALF, DoubleBlockHalf.LOWER);
    }

    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            @Nullable final LivingEntity placer, final ItemStack itemStack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
        if (!(level.getBlockEntity(pos.above()) instanceof final FuzhouMachineBlockEntity machine)) {
            return;
        }
        // ① 手里这台是「复制过属性」的（ctrl+中键）：整套配置照搬
        final CompoundTag nbt = itemStack.getTag();
        if (nbt != null && nbt.contains(FuzhouMachineCopy.TAG_CONFIG)) {
            final CompoundTag config = nbt.getCompound(FuzhouMachineCopy.TAG_CONFIG);
            machine.applyConfig(config.getInt("Mode"), config.getInt("Source"),
                    config.getInt("Custom"), config.getInt("Line"),
                    config.getString("Text"), config.getBoolean("Scroll"));
            return;
        }
        // ② 没有：默认界面（装了方速就方速）
        machine.applyConfig(FangsuTicketUi.loaded()
                        ? FuzhouMachineBlockEntity.MODE_FANGSU
                        : FuzhouMachineBlockEntity.MODE_VANILLA,
                machine.colorSource(), machine.customColor(), machine.lineColor(),
                machine.ledText(), machine.ledScroll());
    }

    /** 拆任一半，另一半一起掉（与原版双高方块一致）。 */
    @Override
    public void onRemove(final BlockState state, final Level level, final BlockPos pos,
                         final BlockState newState, final boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && state.hasProperty(HALF)) {
            final BlockPos other = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
            final BlockState otherState = level.getBlockState(other);
            if (otherState.is(this)) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public ItemStack getCloneItemStack(final BlockGetter level, final BlockPos pos, final BlockState state) {
        return new ItemStack(FuzhouMachines.item());
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new FuzhouMachineBlockEntity(pos, state);
    }

    @Override
    public VoxelShape getShape(final BlockState state, final BlockGetter level,
                               final BlockPos pos, final CollisionContext context) {
        final int index = quarterTurns(state.getValue(FACING));
        return isUpper(state) ? this.upperShapes[index] : this.lowerShapes[index];
    }

    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        // 上下两格是同一台机器：点下半段也照上半段处理（配置存在上半段的方块实体里）
        final BlockPos machinePos = isUpper(state) ? pos : pos.above();

        // ① 刷子：打开配置面板（模式 / 面板颜色 / LED 文字）
        if (player.getItemInHand(hand).is(mtr.Items.BRUSH.get())) {
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (player instanceof final ServerPlayer serverPlayer) {
                MachineConfigNet.open(serverPlayer, machinePos);
            }
            return InteractionResult.SUCCESS;
        }

        // ② 普通右键：按配置好的模式开售票界面（和厦门 / 港铁那两台同一套行为）
        final int mode = level.getBlockEntity(machinePos) instanceof final FuzhouMachineBlockEntity machine
                ? machine.mode() : FuzhouMachineBlockEntity.MODE_FANGSU;

        if (mode == FuzhouMachineBlockEntity.MODE_OFF) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(
                        "message.mtrlte.ticket_machine.powered_off"), true);
            }
            return InteractionResult.SUCCESS;
        }

        if (mode == FuzhouMachineBlockEntity.MODE_FANGSU) {
            if (level.isClientSide) {
                if (FangsuTicketUi.open(Component.translatable("screen.mtrlte.ticket_machine_fuzhou"), pos)) {
                    return InteractionResult.SUCCESS;
                }
                // 客户端没装方速：提示一次，不要把方块顺手放上去
                player.displayClientMessage(Component.translatable(
                        "message.mtrlte.ticket_machine.client_missing"), true);
                return InteractionResult.SUCCESS;
            }
            // 服务端没装方速（客户端装了）：退回原版界面，免得点了没反应
            if (!FangsuTicketUi.loaded()) {
                openVanilla(level, player);
            }
            return InteractionResult.SUCCESS;
        }

        // ③ 原版 MTR 界面：服务端发包
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        openVanilla(level, player);
        return InteractionResult.SUCCESS;
    }

    /** 原版（MTR）售票界面：服务端把「开界面」的包发给点方块的玩家。 */
    private static void openVanilla(final Level level, final Player player) {
        if (player instanceof final ServerPlayer serverPlayer) {
            mtr.packet.PacketTrainDataGuiServer.openTicketMachineScreenS2C(level, serverPlayer);
        }
    }

    @Override
    public void appendHoverText(final ItemStack stack, final BlockGetter level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mtrlte.fuzhou_ticket_machine").withStyle(ChatFormatting.GRAY));
    }

    /** 朝向 → 四分之一圈数（模型默认朝北）。 */
    private static int quarterTurns(final Direction facing) {
        return switch (facing) {
            case EAST -> 1;
            case SOUTH -> 2;
            case WEST -> 3;
            default -> 0;
        };
    }

    private static VoxelShape rotatedBox(final float[] b, final int quarterTurns) {
        double x1 = b[0], y1 = b[1], z1 = b[2], x2 = b[3], y2 = b[4], z2 = b[5];
        for (int i = 0; i < quarterTurns; i++) {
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
