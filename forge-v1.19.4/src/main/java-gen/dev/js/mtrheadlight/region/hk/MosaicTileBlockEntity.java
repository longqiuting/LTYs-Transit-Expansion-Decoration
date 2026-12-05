package dev.js.mtrheadlight.region.hk;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class MosaicTileBlockEntity extends BlockEntity {
   public static final int TILES = 384;
   private static final String TAG_COLORS = "Colors";
   private final int[] colors = new int[384];

   public MosaicTileBlockEntity(BlockPos pos, BlockState state) {
      super(HkMosaicTiles.entityType(), pos, state);
   }

   public int colorOf(int tile) {
      return tile >= 0 && tile < 384 ? this.colors[tile] : 0;
   }

   public void apply(int[] indices, int[] rgb) {
      for(int i = 0; i < indices.length && i < rgb.length; ++i) {
         int index = indices[i];
         if (index >= 0 && index < 384) {
            this.colors[index] = rgb[i] & 16777215;
         }
      }

      this.setChanged();
      this.sync();
   }

   private void sync() {
      if (this.level != null && !this.level.isClientSide) {
         BlockState state = this.getBlockState();
         this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
         this.level.blockEntityChanged(this.worldPosition);
      }
   }

   public void load(CompoundTag nbt) {
      super.load(nbt);
      int[] stored = nbt.getIntArray("Colors");
      int[] previous = (int[])this.colors.clone();
      Arrays.fill(this.colors, 0);
      System.arraycopy(stored, 0, this.colors, 0, Math.min(stored.length, 384));
      // tint 烘在区块网格里，而 BE 数据包不会让客户端重烘 —— 颜色真的变了就补一次。
      if (!Arrays.equals(previous, this.colors) && this.level != null && this.level.isClientSide) {
         MosaicClient.scheduleRerender(this.getBlockPos());
      }

   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      nbt.putIntArray("Colors", (int[])this.colors.clone());
   }

   @Nullable
   public ClientboundBlockEntityDataPacket toUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }
}
