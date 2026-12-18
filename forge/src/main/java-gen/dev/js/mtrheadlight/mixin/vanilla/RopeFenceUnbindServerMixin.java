package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.railing.RopeFenceBlock;
import dev.js.mtrheadlight.railing.RopeFenceBlockEntity;
import dev.js.mtrheadlight.railing.RopeSegmentBlock;
import dev.js.mtrheadlight.railing.RopeSegmentBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ServerPlayerGameMode.class})
public abstract class RopeFenceUnbindServerMixin {
   @Shadow
   protected ServerLevel field_14007;
   @Shadow
   @Final
   protected ServerPlayer field_14008;

   @Inject(
      method = {"processBlockBreakingAction"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void mtrlte$ropeUnbind(BlockPos pos, Action action, Direction direction, int worldHeight, int sequence, CallbackInfo ci) {
      if (action == Action.START_DESTROY_BLOCK) {
         if (pos != null && this.field_14007 != null && this.field_14008 != null && pos.getY() < worldHeight) {
            if (!this.field_14008.isSpectator()) {
               if (this.field_14007.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
                  BlockState state = this.field_14007.getBlockState(pos);
                  if (state.getBlock() instanceof RopeSegmentBlock) {
                     this.field_14008.connection.send(new ClientboundBlockUpdatePacket(pos, state));
                     BlockEntity var12 = this.field_14007.getBlockEntity(pos);
                     if (var12 instanceof RopeSegmentBlockEntity) {
                        RopeSegmentBlockEntity be = (RopeSegmentBlockEntity)var12;
                        Packet<ClientGamePacketListener> update = be.getUpdatePacket();
                        if (update != null) {
                           this.field_14008.connection.send(update);
                        }
                     }

                     ci.cancel();
                  } else if (this.field_14008.isShiftKeyDown()) {
                     if (state.getBlock() instanceof RopeFenceBlock) {
                        if (this.field_14007.mayInteract(this.field_14008, pos)) {
                           this.field_14008.connection.send(new ClientboundBlockUpdatePacket(pos, state));
                           BlockEntity update = this.field_14007.getBlockEntity(pos);
                           if (update instanceof RopeFenceBlockEntity) {
                              RopeFenceBlockEntity be = (RopeFenceBlockEntity)update;
                              Packet<ClientGamePacketListener> updateLted = be.getUpdatePacket();
                              if (updateLted != null) {
                                 this.field_14008.connection.send(updateLted);
                              }
                           }

                           RopeFenceBlock.handleUnbindClick(this.field_14008, this.field_14007, pos);
                           ci.cancel();
                        }
                     }
                  }
               }
            }
         }
      }
   }
}
