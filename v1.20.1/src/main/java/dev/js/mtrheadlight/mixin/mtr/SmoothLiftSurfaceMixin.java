package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.decor.DecorBlocks;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** SmoothLift 1.42 computes the walking surface independently of the baked mesh and collision boxes. */
@Mixin(value = LivingEntity.class, priority = 1200)
abstract class SmoothLiftSurfaceMixin {
    @Inject(method = "surfaceLineOfBlock", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private static void lted$lowerSurface(BlockState state, BlockPos pos, double x, double z, CallbackInfoReturnable<Double> result) {
        if (DecorBlocks.isLoweredStep(state)) result.setReturnValue((state.get(dev.js.mtrheadlight.decor.StationEscalator.BRIDGE)==0?result.getReturnValueD():pos.getY()+1) + dev.js.mtrheadlight.decor.StationEscalator.offset(state,pos,x,z));
    }
}
