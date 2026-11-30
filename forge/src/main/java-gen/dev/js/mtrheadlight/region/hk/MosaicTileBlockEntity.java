// 马赛克瓷砖的方块实体：存 6 面 × 64 块小瓷砖的颜色。
package dev.js.mtrheadlight.region.hk;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 384 块小瓷砖的颜色（{@code 0xRRGGBB}，{@code 0} = 没染过，用贴图原色）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code MosaicTileBlockEntity.java} 一一对应）：
 * {@code readNbt/writeNbt} → {@code load/saveAdditional}，{@code markDirty} → {@code setChanged}，
 * {@code world.updateListeners} → {@code level.sendBlockUpdated}，
 * {@code BlockEntityUpdateS2CPacket.create} → {@link ClientboundBlockEntityDataPacket#create}。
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
        this.setChanged();
        this.sync();
    }

    private void sync() {
        if (this.level == null || this.level.isClientSide) {
            return;
        }
        final BlockState state = this.getBlockState();
        // sendBlockUpdated：让区块网格重建，tint 才会换成新颜色
        this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
    }

    @Override
    public void load(final CompoundTag nbt) {
        super.load(nbt);
        final int[] stored = nbt.getIntArray(TAG_COLORS);
        Arrays.fill(this.colors, 0);
        System.arraycopy(stored, 0, this.colors, 0, Math.min(stored.length, TILES));
    }

    @Override
    protected void saveAdditional(final CompoundTag nbt) {
        super.saveAdditional(nbt);
        nbt.putIntArray(TAG_COLORS, this.colors.clone());
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return this.saveWithoutMetadata();
    }
}
