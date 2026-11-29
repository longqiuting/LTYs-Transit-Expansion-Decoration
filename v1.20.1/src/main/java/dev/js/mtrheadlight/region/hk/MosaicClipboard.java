// 马赛克瓷砖的复制剪贴板：ctrl+中键复制整块 / 面板里复制粘贴单面。
package dev.js.mtrheadlight.region.hk;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;

/**
 * 复制粘贴用的剪贴板（纯客户端，跨方块通用）。
 *
 * <h2>两种粒度</h2>
 * <ul>
 *   <li><b>整块</b>：384 格颜色 —— ctrl + 中键对着瓷砖点时复制，面板里「粘贴整块」贴上；</li>
 *   <li><b>单面</b>：64 格颜色 —— 面板里「复制本面 / 粘贴本面」，做同一面反复用最省事。</li>
 * </ul>
 *
 * <p>复制成功会在操作栏提示「属性已复制」，和柱子那套一个说法。
 */
public final class MosaicClipboard {

    /** 物品 NBT 里存配色的键（和别的 mod 冲突概率极低）。 */
    public static final String TAG_ITEM_COLORS = "MosaicColors";

    private static int[] block = null;
    private static int[] face = null;

    private MosaicClipboard() {
    }

    public static int[] blockData() {
        return block;
    }

    public static int[] faceData() {
        return face;
    }

    public static void setFace(final int[] data) {
        face = data == null ? null : data.clone();
    }

    public static void setBlock(final int[] data) {
        block = data == null ? null : data.clone();
    }

    /**
     * ctrl + 中键：把准星对着的这块瓷砖的 384 个颜色复制进剪贴板。
     *
     * @return {@code true} = 这次「拾取方块」被我们接管了（调用方要取消原版行为）
     */
    public static boolean tryCopy(final MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            return false;
        }
        if (!net.minecraft.client.gui.screen.Screen.hasControlDown()) {
            return false;
        }
        final HitResult target = client.crosshairTarget;
        if (!(target instanceof final BlockHitResult hit) || target.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        if (!(client.world.getBlockEntity(hit.getBlockPos()) instanceof final MosaicTileBlockEntity mosaic)) {
            return false;
        }
        final int[] data = new int[MosaicTileBlockEntity.TILES];
        for (int i = 0; i < data.length; i++) {
            data[i] = mosaic.colorOf(i);
        }
        setBlock(data);

        // 真正的复制：写进手里那块瓷砖物品的 NBT，放下时由 onPlaced 套用
        final net.minecraft.item.ItemStack stack = client.player.getMainHandStack();
        if (stack.isOf(HkMosaicTiles.block().asItem())) {
            final net.minecraft.nbt.NbtCompound nbt = stack.getOrCreateNbt();
            nbt.putIntArray(TAG_ITEM_COLORS, data);
        }

        client.player.sendMessage(Text.translatable("message.mtrlte.mosaic.copied"), true);
        return true;
    }
}
