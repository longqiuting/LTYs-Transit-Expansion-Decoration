// metropolis 的门：隔离期间拒绝列车/外部的 setOpenState，只放行 PSL 自己的调用。
package dev.js.mtrheadlight.mixin.metropolis;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * metropolis 的门：隔离期间拒绝列车/外部的 setOpenState，只放行 PSL 自己的调用
 * （{@code PslDoorOverride.runBypassed} 期间 {@code bypass()} 为 true）。
 *
 * <p>mojmap 版（与 Fabric 侧同名 mixin 一一对应）：目标类字符串不变，
 * {@code World} → {@link Level}（metropolis 的门签名本来就是 mojmap 的 Level）。
 * 软依赖由 {@code mtrlte.forge.metropolis.mixins.json} + {@link MetropolisMixinPlugin} 保证。
 */
@Mixin(targets = "team.dovecotmc.metropolis.block.BlockPSDSmallDoorSemiAuto", remap = false)
public abstract class MetropolisDoorLockMixin {

    @Inject(method = "setOpenState", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$blockSetOpenState(final boolean open, final float openValue, final Level world,
                                       final BlockPos pos, final BlockState state, final CallbackInfo ci) {
        if (world != null && PslDoorOverride.get(world, pos) != null && !PslDoorOverride.bypass()) {
            ci.cancel();
        }
    }
}
