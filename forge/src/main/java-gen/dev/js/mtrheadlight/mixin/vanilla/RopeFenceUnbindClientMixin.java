package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.railing.RopeFenceBlock;
import dev.js.mtrheadlight.railing.RopeSegmentBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({MultiPlayerGameMode.class})
public abstract class RopeFenceUnbindClientMixin {
   @Shadow
   @Final
   private Minecraft field_3712;

   private boolean mtrlte$isRopeSegment(BlockPos pos) {
      return this.field_3712 != null && this.field_3712.level != null && pos != null ? this.field_3712.level.getBlockState(pos).getBlock() instanceof RopeSegmentBlock : false;
   }

   private boolean mtrlte$isSneakOnRopeNode(BlockPos pos) {
      if (this.field_3712 != null && this.field_3712.player != null && this.field_3712.level != null && pos != null) {
         LocalPlayer player = this.field_3712.player;
         if (player.isShiftKeyDown() && !player.isSpectator()) {
            BlockState state = this.field_3712.level.getBlockState(pos);
            return state.getBlock() instanceof RopeFenceBlock;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Inject(
      method = {"attackBlock"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void mtrlte$ropeUnbindAttack(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
      if (this.mtrlte$isRopeSegment(pos)) {
         cir.setReturnValue(false);
         cir.cancel();
      } else if (this.mtrlte$isSneakOnRopeNode(pos)) {
         ((RopeFenceClientInteractionAccessor)this).mtrlte$sendSequencedPacket(this.field_3712.level, (sequence) -> new ServerboundPlayerActionPacket(Action.START_DESTROY_BLOCK, pos, direction, sequence));
         cir.setReturnValue(false);
         cir.cancel();
      }
   }

   @Inject(
      method = {"updateBlockBreakingProgress"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void mtrlte$ropeUnbindHold(BlockPos pos, Direction direction, CallbackInfoReturnable<Boolean> cir) {
      if (this.mtrlte$isRopeSegment(pos) || this.mtrlte$isSneakOnRopeNode(pos)) {
         cir.setReturnValue(false);
         cir.cancel();
      }

   }
}
