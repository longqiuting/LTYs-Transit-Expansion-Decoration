// 隔离期间拒绝方速/列车把门状态改回去：外部写入直接丢弃，只放行 PSL 自己的调用。
package dev.js.mtrheadlight.mixin.fangsu;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 方速的两种门：
 * <ul>
 *   <li>{@code BlockEntityScreendoor} —— 自带 isolation 字段，但我们仍要挡住它自己的列车同步；</li>
 *   <li>{@code BlockEntityAutoPlatformComponent} —— 曲线站台的门，只有 setDoorTarget/setDoorValue，
 *       列车每 tick 都会推，不挡就会和 PSL 抢。</li>
 * </ul>
 */
@Mixin(targets = {
        "com.fangsu.blockEntities.BlockEntityScreendoor",
        "com.fangsu.blockEntities.BlockEntityAutoPlatformComponent"
})
public abstract class FangsuDoorLockMixin {

    @Inject(method = "setDoorTarget", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$blockDoorTarget(final boolean target, final CallbackInfo ci) {
        if (locked()) {
            ci.cancel();
        }
    }

    @Inject(method = "setDoorValue", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$blockDoorValue(final float value, final CallbackInfo ci) {
        if (locked()) {
            ci.cancel();
        }
    }

    private boolean locked() {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final World world = entity.getWorld();
        return world != null
                && PslDoorOverride.get(world, entity.getPos()) != null
                && !PslDoorOverride.bypass();
    }
}
