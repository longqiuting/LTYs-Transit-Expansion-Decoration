// 潜行 + 左键隔离栏节点 = 解绑选择（客户端侧）：本地直接取消 attackBlock / 持续挖掘进度，
// 不发挖掘进度、不出方块裂纹；只按原版序列发一个 START_DESTROY_BLOCK 包让服务端执行解绑。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.railing.RopeFenceBlock;
import dev.js.mtrheadlight.railing.RopeSegmentBlock;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 修复「潜行左键仍然把节点方块拆掉」：原版 {@code ClientPlayerInteractionManager#attackBlock} /
 * {@code updateBlockBreakingProgress} 一旦放行，客户端会本地累计挖掘进度并持续发
 * {@code START/CONTINUE_DESTROY_BLOCK}，服务端侧拦截时机稍晚或只拦一次就会真拆。
 *
 * <p>这里在客户端最前面直接拦：玩家潜行、非旁观、准星方块是 {@link RopeFenceBlock} 时：
 * <ul>
 *   <li>{@code attackBlock} 取消原版流程（不动生存挖掘进度），改发一个原版序列的
 *       {@code START_DESTROY_BLOCK} 给服务端，由 {@code RopeFenceUnbindServerMixin} 处理解绑；</li>
 *   <li>{@code updateBlockBreakingProgress}（按住左键 / 创造连续拆）直接返回 false，不累计进度。</li>
 * </ul>
 * 不潜行 / 别的方块 / 旁观者一律不插手，原版挖掘与拆除节点照旧。
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class RopeFenceUnbindClientMixin {

    @Shadow
    @Final
    private MinecraftClient client;

    private boolean mtrlte$isRopeSegment(final BlockPos pos) {
        if (this.client == null || this.client.world == null || pos == null) {
            return false;
        }
        return this.client.world.getBlockState(pos).getBlock() instanceof RopeSegmentBlock;
    }

    private boolean mtrlte$isSneakOnRopeNode(final BlockPos pos) {
        if (this.client == null || this.client.player == null || this.client.world == null || pos == null) {
            return false;
        }
        final ClientPlayerEntity player = this.client.player;
        if (!player.isSneaking() || player.isSpectator()) {
            return false;
        }
        final BlockState state = this.client.world.getBlockState(pos);
        return state.getBlock() instanceof RopeFenceBlock;
    }

    @Inject(method = "attackBlock", at = @At("HEAD"), cancellable = true)
    private void mtrlte$ropeUnbindAttack(final BlockPos pos, final Direction direction,
                                         final CallbackInfoReturnable<Boolean> cir) {
        if (mtrlte$isRopeSegment(pos)) {
            // 绳索分段方块不可破坏：本地直接取消，不发任何挖掘包。
            cir.setReturnValue(false);
            cir.cancel();
            return;
        }
        if (!mtrlte$isSneakOnRopeNode(pos)) {
            return;
        }
        // 只发开始挖掘包（原版序列，不破坏客户端方块预测/序列确认）→ 服务端混合注入接住做解绑并取消。
        ((RopeFenceClientInteractionAccessor) (Object) this).mtrlte$sendSequencedPacket(
                this.client.world,
                sequence -> new PlayerActionC2SPacket(PlayerActionC2SPacket.Action.START_DESTROY_BLOCK,
                        pos, direction, sequence));
        cir.setReturnValue(false);
        cir.cancel();
    }

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"), cancellable = true)
    private void mtrlte$ropeUnbindHold(final BlockPos pos, final Direction direction,
                                       final CallbackInfoReturnable<Boolean> cir) {
        if (mtrlte$isRopeSegment(pos) || mtrlte$isSneakOnRopeNode(pos)) {
            cir.setReturnValue(false);
            cir.cancel();
        }
    }
}
