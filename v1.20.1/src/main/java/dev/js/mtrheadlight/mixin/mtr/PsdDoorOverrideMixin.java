// 隔离态下屏蔽门的开合覆写（参考方速：门进度 = 隔离 ? 本地目标 : 列车进度）。
package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 只作用于 MTR 的屏蔽门方块实体，且仅当这扇门被 PSL 隔离接管时才生效。 */
@Mixin(targets = "mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase")
public abstract class PsdDoorOverrideMixin {

    @Inject(method = "getOpen(F)F", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideOpen(final float delta, final CallbackInfoReturnable<Float> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final World world = entity.getWorld();
        if (world == null) {
            return;
        }
        final BlockPos pos = entity.getPos();
        final Boolean forced = PslDoorOverride.get(world, pos);
        if (forced != null) {
            cir.setReturnValue(PslDoorOverride.progress(pos, forced, delta));
        }
    }

    @Inject(method = "isOpen", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideIsOpen(final CallbackInfoReturnable<Boolean> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final World world = entity.getWorld();
        if (world == null) {
            return;
        }
        final Boolean forced = PslDoorOverride.get(world, entity.getPos());
        if (forced != null) {
            cir.setReturnValue(forced);
        }
    }
}
