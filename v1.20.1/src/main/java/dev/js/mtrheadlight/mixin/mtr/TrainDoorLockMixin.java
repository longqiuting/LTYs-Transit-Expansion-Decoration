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

/**
 * 只跳过被 PSL 隔离接管的那几扇门；其他屏蔽门照常被列车开关。
 *
 * <h2>为什么目标是 {@code TrainServer} / {@code TrainClient} 而不是 {@code Train}</h2>
 * <p>{@code Train#openDoors(World, Block, BlockPos, int)} 是 <b>abstract</b>（MTR 3.6.x 同样如此），
 * 真正有方法体的是两个子类；往抽象方法注入会静默失败。
 *
 * <h2>为什么 method 必须写完整描述符</h2>
 * <p>{@code TrainServer} 同时有 {@code openDoors()} 与
 * {@code openDoors(World, Block, BlockPos, int)} 两个重载，只写名字时 Mixin 会挑中无参那个并报
 * {@code InvalidInjectionException: Invalid descriptor ...}。描述符里的类名是 intermediary
 * （{@code class_1937/2248/2338}，1.18.2~1.20.1 一致），{@code remap = false} 表示别让 Loom 再重映射这个字符串。
 */
@Mixin(targets = {"mtr.data.TrainServer", "mtr.data.TrainClient"})
public abstract class TrainDoorLockMixin {

    @Inject(method = "openDoors(Lnet/minecraft/class_1937;Lnet/minecraft/class_2248;Lnet/minecraft/class_2338;I)Z",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void lte$skipIsolatedDoors(final World world, final Block block, final BlockPos pos,
                                       final int dwellTicks, final CallbackInfoReturnable<Boolean> cir) {
        if (PslDoorOverride.get(world, pos) != null) {
            // 这扇门已被 PSL 隔离：列车不要开/关它（返回 false = 没找到可开的门）
            cir.setReturnValue(false);
        }
    }
}
