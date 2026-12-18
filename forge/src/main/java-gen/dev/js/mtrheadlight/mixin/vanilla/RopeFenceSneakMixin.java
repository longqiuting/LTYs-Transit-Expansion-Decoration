package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.railing.RopeFenceBlocks;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Player.class})
public abstract class RopeFenceSneakMixin {
   @Inject(
      method = {"shouldCancelInteraction"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void mtrlte$ropeFenceNoCancel(CallbackInfoReturnable<Boolean> cir) {
      Player self = (Player)(Object)this;
      Item ropeFence = RopeFenceBlocks.item();
      if (ropeFence != null) {
         ItemStack main = self.getMainHandItem();
         if (main.is(ropeFence) || self.getOffhandItem().is(ropeFence)) {
            cir.setReturnValue(false);
         }

      }
   }
}
