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
 * <p>目标是 {@code TrainServer} / {@code TrainClient}：MTR 3.2.2 的
 * {@code Train#openDoors(Level, Block, BlockPos, int)} 是 abstract，注入抽象方法只会在启动时 FATAL 或静默失败。
 *
 * <p>{@code method} 写<b>完整 mojmap 描述符</b>：{@code TrainServer} 还有同名的无参
 * {@code openDoors()} 重载，只写方法名时 Mixin 会挑中它并报
 * {@code InvalidInjectionException: Invalid descriptor ...}。
 * Forge 运行期类名就是 official（mojmap），成员名是 SRG，所以这里 {@code remap = false} 且描述符用 mojmap 类名。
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
