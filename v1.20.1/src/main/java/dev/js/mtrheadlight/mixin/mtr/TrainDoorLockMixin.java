// 隔离态的屏蔽门：列车扫门时直接跳过（照方速 TrainMixin 的做法：locked 的门 continue，不碰它）。
package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.block.Block;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 只跳过被 PSL 隔离接管的那几扇门；其他屏蔽门照常被列车开关。 */
@Mixin(targets = "mtr.data.Train")
public abstract class TrainDoorLockMixin {

    @Inject(method = "openDoors", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$skipIsolatedDoors(final World world, final Block block, final BlockPos pos,
                                       final int dwellTicks, final CallbackInfoReturnable<Boolean> cir) {
        if (PslDoorOverride.get(world, pos) != null) {
            // 这扇门已被 PSL 隔离：列车不要开/关它（返回 false = 没找到可开的门）
            cir.setReturnValue(false);
        }
    }
}
