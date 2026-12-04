package dev.js.mtrheadlight.mixin.mtr;

import dev.js.mtrheadlight.xiamen.psl.PslDoorOverride;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 隔离态的屏蔽门：列车扫门时直接跳过（只跳过被 PSL 接管的那几扇）。
 *
 * <p>目标是 {@code TrainServer} / {@code TrainClient}：{@code Train#openDoors(Level, Block, BlockPos, int)}
 * 是 abstract（MTR 3.6.x 也一样），注入抽象方法没有字节码可改。
 *
 * <p>{@code method} 写完整 mojmap 描述符：{@code TrainServer} 另有同名无参 {@code openDoors()}，
 * 只写方法名会让 Mixin 挑中它并报 {@code InvalidInjectionException: Invalid descriptor ...}。
 */
@Mixin(
   targets = {"mtr.data.TrainServer", "mtr.data.TrainClient"}
)
public abstract class TrainDoorLockMixin {
   @Inject(
      method = {"openDoors(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;I)Z"},
      at = {@At("HEAD")},
      cancellable = true,
      remap = false
   )
   private void lte$skipIsolatedDoors(Level world, Block block, BlockPos pos, int dwellTicks, CallbackInfoReturnable<Boolean> cir) {
      if (PslDoorOverride.get(world, pos) != null) {
         cir.setReturnValue(false);
      }

   }
}
