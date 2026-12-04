package dev.js.mtrheadlight.pole;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class AmtrPoleBottomBlockEntity extends BlockEntity {
   public static final int MODE_AUTO = 0;
   public static final int MODE_CUSTOM = 1;
   private static final int RESOLVE_RETRY_TICKS = 100;
   private static final String TAG_MODE = "PoleMode";
   private static final String TAG_COLOR = "PoleColor";
   private static final String TAG_STATION = "PoleStation";
   private int mode = 0;
   private int customColor = -1;
   private int stationColor;
   private long nextResolveTick;

   public AmtrPoleBottomBlockEntity(BlockPos pos, BlockState state) {
      super(PoleBlocks.bottomEntityType(), pos, state);
   }

   public boolean isCustomMode() {
      return this.mode == 1;
   }

   public int customColor() {
      return this.customColor & 16777215;
   }

   public int cacheOnlyColor() {
      if (this.mode == 1) {
         return -16777216 | this.customColor & 16777215;
      } else {
         return this.stationColor == 0 ? -1 : -16777216 | this.stationColor & 16777215;
      }
   }

   public int effectiveColor() {
      if (this.mode == 1) {
         return -16777216 | this.customColor & 16777215;
      } else {
         if (this.stationColor == 0) {
            this.resolveStationColor(false);
         }

         return this.stationColor == 0 ? -1 : -16777216 | this.stationColor & 16777215;
      }
   }

   public static void tick(Level world, BlockPos pos, BlockState state, AmtrPoleBottomBlockEntity pole) {
      if (world != null && !world.isClientSide && pole != null) {
         if (pole.mode == 0 && pole.stationColor == 0) {
            pole.resolveStationColor(false);
         }

      }
   }

   public void setCustomColor(int rgb) {
      this.mode = 1;
      this.customColor = rgb & 16777215;
      this.setChanged();
      this.syncToClients();
   }

   public void resetToStationColor() {
      this.mode = 0;
      this.customColor = -1;
      this.stationColor = 0;
      this.nextResolveTick = 0L;
      this.setChanged();
      this.ensureStationColor();
      this.syncToClients();
   }

   public void applyFromItem(ItemStack stack) {
      if (PoleItemData.isCustom(stack)) {
         this.mode = 1;
         this.customColor = PoleItemData.color(stack);
      } else {
         this.mode = 0;
         this.customColor = -1;
         this.stationColor = 0;
         this.nextResolveTick = 0L;
      }

      this.setChanged();
      this.ensureStationColor();
      this.syncToClients();
   }

   public void applySynced(int newMode, int rgb) {
      this.mode = newMode == 1 ? 1 : 0;
      if (this.mode == 1) {
         this.customColor = rgb & 16777215;
      } else {
         this.stationColor = rgb & 16777215;
         this.nextResolveTick = 0L;
      }

   }

   public void ensureStationColor() {
      if (this.mode == 0 && this.stationColor == 0) {
         this.resolveStationColor(true);
      }

   }

   private void resolveStationColor(boolean force) {
      Level world = this.level;
      if (world != null) {
         long now = world.getGameTime();
         if (force || now >= this.nextResolveTick) {
            this.nextResolveTick = now + 100L;
            int rgb = PoleColors.resolve(world, this.worldPosition);
            if (rgb != 0) {
               this.stationColor = rgb & 16777215;
               if (!world.isClientSide) {
                  this.setChanged();
                  this.syncToClients();
               }

            }
         }
      }
   }

   private void syncToClients() {
      Level world = this.level;
      if (world != null && !world.isClientSide) {
         try {
            BlockState state = world.getBlockState(this.worldPosition);
            world.sendBlockUpdated(this.worldPosition, state, state, 2);
         } catch (Throwable var4) {
            LteLog.LOGGER.debug("[lte] pole at {} could not refresh listeners", this.worldPosition, var4);
         }

         try {
            int raw = this.mode == 1 ? this.customColor & 16777215 : this.stationColor & 16777215;
            PoleNet.sendSync(world, this.worldPosition, this.mode, raw);
         } catch (Throwable var3) {
            LteLog.LOGGER.debug("[lte] pole at {} could not push its colour", this.worldPosition, var3);
         }

      }
   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      nbt.putInt("PoleMode", this.mode);
      nbt.putInt("PoleColor", this.customColor & 16777215);
      nbt.putInt("PoleStation", this.stationColor & 16777215);
   }

   public void load(CompoundTag nbt) {
      super.load(nbt);
      this.mode = nbt.getInt("PoleMode") == 1 ? 1 : 0;
      int color = nbt.getInt("PoleColor");
      this.customColor = color == 0 ? -1 : color & 16777215;
      this.stationColor = nbt.getInt("PoleStation") & 16777215;
      this.nextResolveTick = 0L;
   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }

   public Packet<ClientGamePacketListener> getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }
}
