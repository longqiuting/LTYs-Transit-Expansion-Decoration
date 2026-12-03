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
 * <p>MTR 3.2.2（1.19.4）的 {@code Train#openDoors(World, Block, BlockPos, int)} 是
 * <b>abstract</b>（javap：{@code protected abstract boolean openDoors(...)}），真正有方法体的是
 * 两个子类 —— 抽象方法上没有字节码，往 {@code mtr.data.Train} 上注入会静默失败。
 * 所以这里同时挂服务端与客户端两份实现（{@code @Mixin(targets = {...})}），
 * 语义和 1.20.1 那份完全一样：这扇门被隔离 → 返回 false（没找到可开的门）。
 *
 * <p>注入失败也不会崩启动：mixins json 里 {@code injectors.defaultRequire = 0}。
 */
@Mixin(targets = {"mtr.data.TrainServer", "mtr.data.TrainClient"})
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
