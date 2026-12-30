package dev.js.mtrheadlight.mixin.fangsu;

import dev.js.mtrheadlight.machine.FangsuMachines;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Only Fangsu's v2 device lookups see the adapter. All normal world lookups keep LTED's own entity. */
@Pseudo
@Mixin(targets = "com.fangsu.ticketSystem.v2.TicketPackets", remap = false)
public abstract class FangsuTicketPacketsMixin {
    // The two-argument overload only checks for a barrier. Device validation is in open(..., boolean).
    @Redirect(method = {"open(Lnet/minecraft/class_3222;Lnet/minecraft/class_2338;Z)V", "snapshot", "handle"}, remap = false, require = 0,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/class_1937;method_8321(Lnet/minecraft/class_2338;)Lnet/minecraft/class_2586;"))
    private static BlockEntity lte$ticketDevice(World world, BlockPos pos) {
        return FangsuMachines.at(world, pos);
    }
}
