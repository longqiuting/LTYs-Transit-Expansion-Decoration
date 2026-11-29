package dev.js.mtrheadlight.mixin.metropolis;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** metropolis 的门：隔离期间拒绝列车/外部的 setOpenState，只放行 PSL 自己的调用。 */
@Mixin(targets = "team.dovecotmc.metropolis.block.BlockPSDSmallDoorSemiAuto")
public abstract class MetropolisDoorLockMixin {

    @Inject(method = "setOpenState", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$blockSetOpenState(final boolean open, final float openValue, final World world,
                                       final BlockPos pos, final BlockState state, final CallbackInfo ci) {
        if (world != null && PslDoorOverride.get(world, pos) != null && !PslDoorOverride.bypass()) {
            ci.cancel();
        }
    }
}
