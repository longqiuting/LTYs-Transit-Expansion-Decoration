package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.pole.PoleClient;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachineCopy;
import dev.js.mtrheadlight.region.hk.MosaicClipboard;
import dev.js.mtrheadlight.xiamen.pids.PidsCopy;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Minecraft.class})
public abstract class MinecraftClientPickMixin {
   @Inject(
      method = {"doItemPick"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void lte$poleCopyProperties(CallbackInfo ci) {
      if (PoleClient.tryCopyProperties((Minecraft)(Object)this)) {
         ci.cancel();
      } else if (FuzhouMachineCopy.tryCopy((Minecraft)(Object)this)) {
         ci.cancel();
      } else if (PidsCopy.tryCopy((Minecraft)(Object)this)) {
         ci.cancel();
      } else {
         if (MosaicClipboard.tryCopy((Minecraft)(Object)this)) {
            ci.cancel();
         }

      }
   }
}
