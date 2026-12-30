package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.xiamen.PsdLcdItem;
import mtr.block.BlockPSDTop;
import mtr.mappings.BlockDirectionalMapper;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** MTR normally forwards the break to the lower block before running the standard break effects. */
@Mixin(BlockPSDTop.class)
public abstract class PsdHeaderBreakMixin extends BlockDirectionalMapper {
    protected PsdHeaderBreakMixin(Settings settings) { super(settings); }

    @Inject(method = "onBreak", at = @At("HEAD"), cancellable = true, require = 1)
    private void lted$detachHeader(World world, BlockPos pos, BlockState state, PlayerEntity player, CallbackInfo ci) {
        if (!PsdLcdItem.heldBy(player)) return;
        super.onBreak(world, pos, state, player);
        ci.cancel();
    }
}
