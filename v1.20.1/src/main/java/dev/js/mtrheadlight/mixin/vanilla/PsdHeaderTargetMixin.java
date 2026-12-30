package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.xiamen.PsdLcdItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class PsdHeaderTargetMixin {
    @Unique private BlockPos lted$header;

    @ModifyVariable(method = "attackBlock", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private BlockPos lted$targetHeader(BlockPos pos) {
        lted$header = null;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || !PsdLcdItem.heldBy(client.player)) return pos;
        BlockPos target = PsdLcdItem.target(client.world, pos,
                client.crosshairTarget instanceof BlockHitResult hit ? hit : null);
        if (PsdLcdItem.isHeader(client.world.getBlockState(target))) lted$header = target.toImmutable();
        return target;
    }

    // One press removes one header. Holding the button must not continue through the gap.
    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"), cancellable = true, require = 1)
    private void lted$stopAfterPanel(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> result) {
        if (lted$header == null) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null || !PsdLcdItem.heldBy(client.player)) {
            lted$header = null;
        } else if (!lted$header.equals(pos) || !PsdLcdItem.isHeader(client.world.getBlockState(pos))) {
            result.setReturnValue(false);
        }
    }
}
