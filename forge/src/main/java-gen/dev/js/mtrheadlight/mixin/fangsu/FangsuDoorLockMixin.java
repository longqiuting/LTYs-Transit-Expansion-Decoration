package dev.js.mtrheadlight.mixin.fangsu;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(
   targets = {"com.fangsu.blockEntities.BlockEntityScreendoor", "com.fangsu.blockEntities.BlockEntityAutoPlatformComponent"}
)
public abstract class FangsuDoorLockMixin {
   @Inject(
      method = {"setDoorTarget"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$blockDoorTarget(boolean target, CallbackInfo ci) {
      if (this.locked()) {
         ci.cancel();
      }

   }

   @Inject(
      method = {"setDoorValue"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$blockDoorValue(float value, CallbackInfo ci) {
      if (this.locked()) {
         ci.cancel();
      }

   }

   private boolean locked() {
      BlockEntity entity = (BlockEntity)(Object)this;
      Level world = entity.getLevel();
      return world != null && PslDoorOverride.get(world, entity.getBlockPos()) != null && !PslDoorOverride.bypass();
   }
}
