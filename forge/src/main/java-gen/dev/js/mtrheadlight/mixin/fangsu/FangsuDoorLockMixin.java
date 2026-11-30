// 隔离期间拒绝方速/列车把门状态改回去：外部写入直接丢弃，只放行 PSL 自己的调用。
package dev.js.mtrheadlight.mixin.fangsu;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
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
 *
 * <p>mojmap 版（与 Fabric 侧同名 mixin 一一对应）：目标类字符串不变（方速自己的类名），
 * {@code getWorld() / getPos()} → {@code getLevel() / getBlockPos()}，{@code World} → {@link Level}。
 *
 * <p><b>软依赖</b>：整份配置由 {@code mtrlte.forge.fangsu.mixins.json} 单独携带，
 * 插件 {@link FangsuMixinPlugin} 在没装方速时让 {@code shouldApplyMixin} 恒 false ——
 * 不装方速既不会报错也不会加载这里的任何注入。
 */
@Mixin(targets = {
        "com.fangsu.blockEntities.BlockEntityScreendoor",
        "com.fangsu.blockEntities.BlockEntityAutoPlatformComponent"
}, remap = false)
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
        final Level world = entity.getLevel();
        return world != null
                && PslDoorOverride.get(world, entity.getBlockPos()) != null
                && !PslDoorOverride.bypass();
    }
}
