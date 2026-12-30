package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.decor.StationEscalator;
import mtr.block.BlockEscalatorBase;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=BlockEscalatorBase.class,remap=false)
public abstract class EscalatorConnectionMixin {
    @Inject(method="getOrientation",at=@At("HEAD"),cancellable=true,remap=false)
    private void lte$join(BlockView world, BlockPos pos, BlockState state, CallbackInfoReturnable<Object> result) {
        Object section=StationEscalator.mixedSection(world,pos,state);
        if(section!=null)result.setReturnValue(section);
    }
}
