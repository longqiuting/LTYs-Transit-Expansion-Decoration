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
 * <p>MTR 3.2.2 的 {@code Train#openDoors(World, Block, BlockPos, int)} 是 <b>abstract</b>
 * （javap：{@code protected abstract boolean openDoors(...)}），真正有方法体的是两个子类 ——
 * 抽象方法上没有字节码，往 {@code mtr.data.Train} 上注入会静默失败（1.20.1 的 3.6.x 同样如此）。
 *
 * <h2>为什么 method 必须写完整描述符</h2>
 * <p>{@code TrainServer} 同时有两个重载：{@code openDoors()} 与
 * {@code openDoors(World, Block, BlockPos, int)}。只写方法名时 Mixin 会挑中<b>无参</b>那个，
 * 实机报错为：
 * <pre>
 * InvalidInjectionException: Invalid descriptor ... lte$skipIsolatedDoors(Level, Block, BlockPos, int, CallbackInfoReturnable)
 * Expected (CallbackInfoReturnable) but found (Level, Block, BlockPos, int, CallbackInfoReturnable)
 * </pre>
 * 所以这里写死描述符（{@code (...)Z} = 返回 boolean）。
 *
 * <p>Fabric 运行期是 intermediary 命名，描述符里的类名必须是
 * {@code class_1937}/{@code class_2248}/{@code class_2338}（World/Block/BlockPos 的 intermediary 名，
 * 1.18.2 / 1.19.2 / 1.19.4 / 1.20.1 全部相同）；{@code remap = false} 表示别让 Loom 再去重映射这个字符串。
 * 副作用：yarn 命名的 dev 环境（runClient）里这个字符串匹配不上，注入会被跳过 —— 只影响开发环境，
 * 不影响产物 jar。
 *
 * <p>注入失败也不会崩启动：mixins json 里 {@code injectors.defaultRequire = 0}。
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
