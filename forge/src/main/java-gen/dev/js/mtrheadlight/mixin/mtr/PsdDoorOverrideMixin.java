// 隔离态下屏蔽门的开合覆写（参考方速：门进度 = 隔离 ? 本地目标 : 列车进度）。
package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 只作用于 MTR 的屏蔽门方块实体，且仅当这扇门被 PSL 隔离接管时才生效。
 *
 * <p>mojmap 版（与 Fabric 侧同名 mixin 一一对应）：目标仍是
 * {@code mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase}（MTR 自己的类名/方法名不变），
 * 方法体里的 {@code getWorld() / getPos()} 换成 mojmap 的 {@code getLevel() / getBlockPos()}，
 * {@code World} → {@link Level}。四个注入点与原版一一对应：
 * <ul>
 *   <li>{@code getOpen(F)F} —— 覆写开合进度（14 tick 动画，按世界时间推进）；</li>
 *   <li>{@code isOpen()Z} —— 覆写「是否开」，列车/红石判定都走它；</li>
 *   <li>{@code getOpenValue()I} —— <b>门灯</b>：MTR 用它判断 off / 闪 / 常亮，
 *       隔离时直接给 32 或 0，于是门灯不跟列车闪；</li>
 *   <li>{@code setOpen(I)V} —— 隔离期间任何外部 setOpen（列车、红石、方块 tick）全部丢掉。</li>
 * </ul>
 *
 * <p>{@code PslDoorOverride.get} 返回 null（这扇门没被隔离）时四条注入全部提前返回，
 * 门的行为与未装本模组完全一致。
 */
@Mixin(targets = "mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase", remap = false)
public abstract class PsdDoorOverrideMixin {

    @Shadow private float openClient;

    @Inject(method = "getOpen(F)F", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideOpen(final float delta, final CallbackInfoReturnable<Float> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final Level world = entity.getLevel();
        if (world == null) {
            return;
        }
        final BlockPos pos = entity.getBlockPos();
        final Boolean forced = PslDoorOverride.get(world, pos);
        if (forced != null) {
            cir.setReturnValue(PslDoorOverride.progress(world, pos, forced, delta, this.openClient / 32.0F));
        }
    }

    @Inject(method = "isOpen()Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideIsOpen(final CallbackInfoReturnable<Boolean> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final Level world = entity.getLevel();
        if (world == null) {
            return;
        }
        final Boolean forced = PslDoorOverride.get(world, entity.getBlockPos());
        if (forced != null) {
            cir.setReturnValue(forced);
        }
    }

    /** 门灯：MTR 用 getOpenValue() 判断 off / 闪 / 常亮 —— 隔离时跟着我们的目标走。 */
    @Inject(method = "getOpenValue()I", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$overrideOpenValue(final CallbackInfoReturnable<Integer> cir) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final Level world = entity.getLevel();
        if (world == null) {
            return;
        }
        final Boolean forced = PslDoorOverride.get(world, entity.getBlockPos());
        if (forced != null) {
            cir.setReturnValue(forced ? 32 : 0);
        }
    }

    /** 隔离期间任何外部 setOpen（列车、红石、方块 tick）全部丢掉。 */
    @Inject(method = "setOpen(I)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$blockSetOpen(final int open, final CallbackInfo ci) {
        final BlockEntity entity = (BlockEntity) (Object) this;
        final Level world = entity.getLevel();
        if (world != null && PslDoorOverride.get(world, entity.getBlockPos()) != null) {
            ci.cancel();
        }
    }
}
