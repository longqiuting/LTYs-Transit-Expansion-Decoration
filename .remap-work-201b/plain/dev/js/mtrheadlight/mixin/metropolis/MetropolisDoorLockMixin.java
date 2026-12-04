package dev.js.mtrheadlight.mixin.metropolis;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   targets = {"team.dovecotmc.metropolis.block.BlockPSDSmallDoorSemiAuto"}
)
public abstract class MetropolisDoorLockMixin {
   @Inject(
      method = {"setOpenState"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$blockSetOpenState(boolean open, float openValue, Level world, BlockPos pos, BlockState state, CallbackInfo ci) {
      if (world != null && PslDoorOverride.get(world, pos) != null && !PslDoorOverride.bypass()) {
         ci.cancel();
      }

   }
}
