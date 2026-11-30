// 马赛克瓷砖：6 面 × 8×8 小瓷砖各自染色（颜色存在方块实体里，渲染走原版 tint）。
package dev.js.mtrheadlight.region.hk;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 港铁彩虹马赛克瓷砖。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code MosaicTileBlock.java} 一一对应）：
 * {@code BlockEntityProvider} → {@code EntityBlock}，{@code getRenderType} → {@code getRenderShape}，
 * {@code createBlockEntity} → {@code newBlockEntity}，{@code onUse} → {@code use}，
 * {@code onPlaced} → {@code setPlacedBy}，{@code appendTooltip} → {@code appendHoverText}，
 * {@code getNbt} → {@code getTag}，{@code World} → {@code Level}。
 *
 * <h2>为什么不用 BER</h2>
 * 模型已经按「每块小瓷砖一个 element」拆好（{@code gen-mosaic-block.js} 生成的 384 个面，
 * 每个面一个 tintindex），颜色由原版染色管线按 tintindex 取 —— 和 MTR 的车站色方块同一条路，
 * 没有渲染器开销。
 *
 * <h2>代价</h2>
 * tint 是烘进区块网格的，改色必须重建区块网格，所以面板里是「<b>只预览、确认才提交</b>」：
 * 一次确认才重建一次，连续涂抹不会卡。
 */
public class MosaicTileBlock extends Block implements EntityBlock {

    public MosaicTileBlock(final BlockBehaviour.Properties settings) {
        super(settings);
    }

    @Override
    public RenderShape getRenderShape(final BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(final BlockPos pos, final BlockState state) {
        return new MosaicTileBlockEntity(pos, state);
    }

    /** 空手右键什么都不做；拿刷子右键才打开染色面板。 */
    @Override
    public InteractionResult use(final BlockState state, final Level level, final BlockPos pos,
                                 final Player player, final InteractionHand hand, final BlockHitResult hit) {
        // 只有拿刷子右键才进染色面板；空手 / 其它物品右键什么都不做
        if (!player.isHolding(mtr.Items.BRUSH.get())) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof final ServerPlayer serverPlayer) {
            MosaicNet.open(serverPlayer, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /** 放下时若手里那块瓷砖带配色（ctrl+中键复制过），直接套到新的方块上。 */
    @Override
    public void setPlacedBy(final Level level, final BlockPos pos, final BlockState state,
                            @Nullable final LivingEntity placer, final ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) {
            return;
        }
        final CompoundTag nbt = stack.getTag();
        if (nbt == null || !nbt.contains(MosaicClipboard.TAG_ITEM_COLORS)) {
            return;
        }
        final int[] data = nbt.getIntArray(MosaicClipboard.TAG_ITEM_COLORS);
        if (data.length != MosaicTileBlockEntity.TILES) {
            return;
        }
        if (level.getBlockEntity(pos) instanceof final MosaicTileBlockEntity mosaic) {
            final int[] indices = new int[data.length];
            for (int i = 0; i < indices.length; i++) {
                indices[i] = i;
            }
            mosaic.apply(indices, data);
        }
    }

    @Override
    public void appendHoverText(final ItemStack stack, final BlockGetter level,
                                final List<Component> tooltip, final TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mtrlte.hk_mosaic_tile").withStyle(ChatFormatting.GRAY));
    }
}
