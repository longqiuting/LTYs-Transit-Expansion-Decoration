// 隔离态的屏蔽门：列车扫门时直接跳过（照方速 TrainMixin 的做法：locked 的门 continue，不碰它）。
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
 * 只跳过被 PSL 隔离接管的那几扇门；其他屏蔽门（含端门）照常被列车开关。
 *
 * <p>mojmap 版（与 Fabric 侧同名 mixin 一一对应）：目标 {@code mtr.data.Train}，
 * 注入点 {@code openDoors(Level, Block, BlockPos, int):boolean}
 * （用完整描述符，避开无参重载 {@code openDoors()}），
 * {@code World} → {@link Level}。
 */
@Mixin(targets = "mtr.data.Train", remap = false)
public abstract class TrainDoorLockMixin {

    @Inject(
            method = "openDoors(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/Block;"
                    + "Lnet/minecraft/core/BlockPos;I)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$skipIsolatedDoors(final Level world, final Block block, final BlockPos pos,
                                       final int dwellTicks, final CallbackInfoReturnable<Boolean> cir) {
        if (PslDoorOverride.get(world, pos) != null) {
            // 这扇门已被 PSL 隔离：列车不要开/关它（返回 false = 没找到可开的门）
            cir.setReturnValue(false);
        }
    }
}
