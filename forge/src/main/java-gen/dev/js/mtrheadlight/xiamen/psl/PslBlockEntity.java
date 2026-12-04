package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class PslBlockEntity extends BlockEntity {
   private static final String TAG_ISOLATE = "Isolate";
   private static final String TAG_PLATFORM = "PlatformId";
   private static final String TAG_DESIRED = "DesiredOpen";
   private boolean isolate;
   private long platformId;
   private boolean desiredOpen;
   private int tickCounter;
   private boolean wasIsolated;
   private boolean notified;

   public PslBlockEntity(BlockPos pos, BlockState state) {
      super(PslObjects.entityType(), pos, state);
   }

   public boolean isolated() {
      return this.isolate;
   }

   public long platformId() {
      return this.platformId;
   }

   public void setPlatformId(long id) {
      this.platformId = id;
      this.setChanged();
      this.sync();
   }

   public boolean desiredOpen() {
      return this.desiredOpen;
   }

   public void setDesiredOpen(boolean value) {
      this.desiredOpen = value;
      this.setChanged();
   }

   public static void tick(Level world, BlockPos pos, BlockState state, PslBlockEntity entity) {
      if (!world.isClientSide) {
         PslRegistry.register(world, entity.platformId, pos);
         if (!entity.isolate) {
            if (entity.wasIsolated) {
               entity.wasIsolated = false;
               PslDoors.clearIsolation(world, entity.platformId);
            }

         } else if (!entity.notified) {
            entity.notified = true;
            entity.wasIsolated = true;
            PslDoors.applyIsolation(world, entity.platformId, entity.desiredOpen, true);
         } else {
            entity.wasIsolated = true;
            if (++entity.tickCounter >= 2) {
               entity.tickCounter = 0;
               PslDoors.applyIsolation(world, entity.platformId, entity.desiredOpen, false);
            }
         }
      }
   }

   public void setIsolate(boolean value) {
      this.isolate = value;
      this.setChanged();
      this.sync();
   }

   public void bindPlatform(Level world, BlockPos pos) {
      if (!world.isClientSide) {
         try {
            RailwayData data = RailwayData.getInstance(world);
            if (data == null) {
               return;
            }

            long found = 0L;

            try {
               found = RailwayData.getClosePlatformId(data.platforms, data.dataCache, pos, 8, 6, 6);
            } catch (Throwable var7) {
               found = 0L;
            }

            if (found == 0L) {
               Platform platform = RailwayData.getPlatformByPos(data.platforms, pos);
               if (platform != null) {
                  found = platform.id;
               }
            }

            if (found != 0L) {
               this.platformId = found;
               this.setChanged();
               this.sync();
            }
         } catch (Throwable var8) {
            LteLog.LOGGER.debug("[lte] psl: could not bind a platform", var8);
         }

      }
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
      this.isolate = nbt.getBoolean("Isolate");
      this.platformId = nbt.getLong("PlatformId");
      this.desiredOpen = nbt.getBoolean("DesiredOpen");
   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      nbt.putBoolean("Isolate", this.isolate);
      nbt.putLong("PlatformId", this.platformId);
      nbt.putBoolean("DesiredOpen", this.desiredOpen);
   }

   @Nullable
   public ClientboundBlockEntityDataPacket toUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }
}
