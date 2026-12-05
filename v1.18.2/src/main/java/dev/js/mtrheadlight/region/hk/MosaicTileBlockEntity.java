// 马赛克瓷砖的方块实体：存 6 面 × 64 块小瓷砖的颜色。
package dev.js.mtrheadlight.region.hk;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * 384 块小瓷砖的颜色（{@code 0xRRGGBB}，{@code 0} = 没染过，用贴图原色）。
 *
 * <p>索引规则和模型生成器一致：{@code face * 64 + row * 8 + col}，
 * 面顺序 north(0) / south(1) / east(2) / west(3) / up(4) / down(5)。
 */
public class MosaicTileBlockEntity extends BlockEntity {

    /** 面数 × 每面 64 块。 */
    public static final int TILES = 384;
    private static final String TAG_COLORS = "Colors";

    private final int[] colors = new int[TILES];

    public MosaicTileBlockEntity(final BlockPos pos, final BlockState state) {
        super(HkMosaicTiles.entityType(), pos, state);
    }

    public int colorOf(final int tile) {
        return tile >= 0 && tile < TILES ? this.colors[tile] : 0;
    }

    /**
     * 批量写颜色（面板点「确认」时一次写完）。
     *
     * @param indices 要改的瓷砖下标
     * @param rgb     对应的颜色（{@code 0} = 恢复贴图原色）
     */
    public void apply(final int[] indices, final int[] rgb) {
        for (int i = 0; i < indices.length && i < rgb.length; i++) {
            final int index = indices[i];
            if (index >= 0 && index < TILES) {
                this.colors[index] = rgb[i] & 0xFFFFFF;
            }
        }
        this.markDirty();
        this.sync();
    }

    private void sync() {
        if (this.world == null || this.world.isClient) {
            return;
        }
        final BlockState state = this.getCachedState();
        // updateListeners：让区块网格重建，tint 才会换成新颜色
        this.world.updateListeners(this.pos, state, state, 3);
        this.world.markDirty(this.pos);
    }

    @Override
    public void readNbt(final NbtCompound nbt) {
        super.readNbt(nbt);
        final int[] stored = nbt.getIntArray(TAG_COLORS);
        final int[] previous = this.colors.clone();
        java.util.Arrays.fill(this.colors, 0);
        System.arraycopy(stored, 0, this.colors, 0, Math.min(stored.length, TILES));
        // tint 烘在区块网格里，而 BE 数据包不会让客户端重烘 —— 颜色真的变了就补一次。
        if (!java.util.Arrays.equals(previous, this.colors)
                && this.world != null && this.world.isClient) {
            MosaicClient.scheduleRerender(this.getPos());
        }
    }

    @Override
    public void writeNbt(final NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putIntArray(TAG_COLORS, this.colors.clone());
    }

    @Nullable
    @Override
    public BlockEntityUpdateS2CPacket toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return this.createNbt();
    }
}
