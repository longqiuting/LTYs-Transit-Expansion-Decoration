package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(
   targets = {"mtr.data.TrainServer", "mtr.data.TrainClient"}
)
public abstract class TrainDoorLockMixin {
   @Inject(
      method = {"openDoors(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;I)Z"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$skipIsolatedDoors(Level world, Block block, BlockPos pos, int dwellTicks, CallbackInfoReturnable<Boolean> cir) {
      if (PslDoorOverride.get(world, pos) != null) {
         cir.setReturnValue(false);
      }

   }
}
