package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(
   targets = {"mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase"}
)
public abstract class PsdDoorOverrideMixin {
   @Shadow
   private float openClient;

   @Inject(
      method = {"getOpen(F)F"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$overrideOpen(float delta, CallbackInfoReturnable<Float> cir) {
      BlockEntity entity = (BlockEntity)(Object)this;
      Level world = entity.getLevel();
      if (world != null) {
         BlockPos pos = entity.getBlockPos();
         Boolean forced = PslDoorOverride.get(world, pos);
         if (forced != null) {
            cir.setReturnValue(PslDoorOverride.progress(world, pos, forced, delta, this.openClient / 32.0F));
         }

      }
   }

   @Inject(
      method = {"isOpen"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$overrideIsOpen(CallbackInfoReturnable<Boolean> cir) {
      BlockEntity entity = (BlockEntity)(Object)this;
      Level world = entity.getLevel();
      if (world != null) {
         Boolean forced = PslDoorOverride.get(world, entity.getBlockPos());
         if (forced != null) {
            cir.setReturnValue(forced);
         }

      }
   }

   @Inject(
      method = {"getOpenValue"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$overrideOpenValue(CallbackInfoReturnable<Integer> cir) {
      BlockEntity entity = (BlockEntity)(Object)this;
      Level world = entity.getLevel();
      if (world != null) {
         Boolean forced = PslDoorOverride.get(world, entity.getBlockPos());
         if (forced != null) {
            cir.setReturnValue(forced ? 32 : 0);
         }

      }
   }

   @Inject(
      method = {"setOpen"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$blockSetOpen(int open, CallbackInfo ci) {
      BlockEntity entity = (BlockEntity)(Object)this;
      Level world = entity.getLevel();
      if (world != null && PslDoorOverride.get(world, entity.getBlockPos()) != null) {
         ci.cancel();
      }

   }
}
