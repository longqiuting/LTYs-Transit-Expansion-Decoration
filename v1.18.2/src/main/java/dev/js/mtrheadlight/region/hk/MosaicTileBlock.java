// 马赛克瓷砖：6 面 × 8×8 小瓷砖各自染色（颜色存在方块实体里，渲染走原版 tint）。
package dev.js.mtrheadlight.region.hk;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 港铁彩虹马赛克瓷砖。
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
public class MosaicTileBlock extends Block implements BlockEntityProvider {

    public MosaicTileBlock(final AbstractBlock.Settings settings) {
        super(settings);
    }

    @Override
    public BlockRenderType getRenderType(final BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new MosaicTileBlockEntity(pos, state);
    }

    /** 空手右键打开染色面板。 */
    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        // 只有拿刷子右键才进染色面板；空手 / 其它物品右键什么都不做
        if (!player.isHolding(mtr.Items.BRUSH.get())) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (player instanceof final ServerPlayerEntity serverPlayer) {
            MosaicNet.open(serverPlayer, pos);
        }
        return ActionResult.SUCCESS;
    }

    /** 放下时若手里那块瓷砖带配色（ctrl+中键复制过），直接套到新的方块上。 */
    @Override
    public void onPlaced(final World world, final BlockPos pos, final BlockState state,
                         final net.minecraft.entity.LivingEntity placer, final ItemStack stack) {
        super.onPlaced(world, pos, state, placer, stack);
        if (world.isClient) {
            return;
        }
        final net.minecraft.nbt.NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.contains(MosaicClipboard.TAG_ITEM_COLORS)) {
            return;
        }
        final int[] data = nbt.getIntArray(MosaicClipboard.TAG_ITEM_COLORS);
        if (data.length != MosaicTileBlockEntity.TILES) {
            return;
        }
        if (world.getBlockEntity(pos) instanceof final MosaicTileBlockEntity mosaic) {
            final int[] indices = new int[data.length];
            for (int i = 0; i < indices.length; i++) {
                indices[i] = i;
            }
            mosaic.apply(indices, data);
        }
    }

    @Override
    public void appendTooltip(final ItemStack stack, final net.minecraft.world.BlockView world,
                              final List<Text> tooltip, final net.minecraft.client.item.TooltipContext context) {
        tooltip.add(new net.minecraft.text.TranslatableText("tooltip.mtrlte.hk_mosaic_tile").formatted(Formatting.GRAY));
    }
}
