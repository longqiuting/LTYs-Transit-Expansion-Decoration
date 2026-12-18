// 潜行 + 左键隔离栏节点 = 解绑选择（服务端权威）：在 ServerPlayerInteractionManager#processBlockBreakingAction
// 最前面拦 START_DESTROY_BLOCK，潜行点节点时只做解绑、回方块状态并取消原版挖掘，不拆方块；
// 没潜行 / 别的方块照旧走原版挖掘（节点可正常拆）。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.railing.RopeFenceBlock;
import dev.js.mtrheadlight.railing.RopeFenceBlockEntity;
import dev.js.mtrheadlight.railing.RopeSegmentBlock;
import dev.js.mtrheadlight.railing.RopeSegmentBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerActionC2SPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 为什么原来的 Fabric {@code AttackBlockCallback} 拦不住：0.92.x 的服务端注入点确实在
 * {@code processBlockBreakingAction} 的 HEAD，但「START 被取消」只挡服务端开始累计破坏进度；
 * 客户端本地仍会照常累计/显示挖掘进度并持续发包（创造模式更是直接走完成流程），实测仍会把节点拆掉。
 * 这里客户端 + 服务端两侧都在最前面拦（见 {@link RopeFenceUnbindClientMixin}），
 * 服务端这一侧只在 {@code START_DESTROY_BLOCK} 上触发一次：潜行 + 主手动作 + 点隔离栏节点
 * → 回发当前方块状态 + 方块实体 NBT（防客户端预测拆掉）、调用两段式解绑、取消原版逻辑。
 */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class RopeFenceUnbindServerMixin {

    @Shadow
    protected ServerWorld world;

    @Shadow
    @Final
    protected ServerPlayerEntity player;

    @Inject(method = "processBlockBreakingAction", at = @At("HEAD"), cancellable = true)
    private void mtrlte$ropeUnbind(final BlockPos pos, final PlayerActionC2SPacket.Action action,
                                   final Direction direction, final int worldHeight, final int sequence,
                                   final CallbackInfo ci) {
        if (action != PlayerActionC2SPacket.Action.START_DESTROY_BLOCK) {
            return;
        }
        if (pos == null || this.world == null || this.player == null || pos.getY() >= worldHeight) {
            return;
        }
        // 条件：潜行（主手触发的左键）、非旁观、目标方块是隔离栏节点、有修改权限。
        if (this.player.isSpectator()) {
            return;
        }
        if (!this.world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
            return;
        }
        final BlockState state = this.world.getBlockState(pos);
        if (state.getBlock() instanceof RopeSegmentBlock) {
            // 绳索分段方块不允许被玩家破坏：回发方块/方块实体状态并取消任何挖掘动作。
            this.player.networkHandler.sendPacket(new BlockUpdateS2CPacket(pos, state));
            if (this.world.getBlockEntity(pos) instanceof RopeSegmentBlockEntity be) {
                final Packet<ClientPlayPacketListener> update = be.toUpdatePacket();
                if (update != null) {
                    this.player.networkHandler.sendPacket(update);
                }
            }
            ci.cancel();
            return;
        }
        if (!this.player.isSneaking()) {
            return;
        }
        if (!(state.getBlock() instanceof RopeFenceBlock)) {
            return;
        }
        if (!this.world.canPlayerModifyAt(this.player, pos)) {
            return;
        }
        // 先把权威方块状态与方块实体 NBT 回发给客户端（防止客户端本地预测/残留挖掘进度）。
        this.player.networkHandler.sendPacket(new BlockUpdateS2CPacket(pos, state));
        if (this.world.getBlockEntity(pos) instanceof RopeFenceBlockEntity be) {
            final Packet<ClientPlayPacketListener> update = be.toUpdatePacket();
            if (update != null) {
                this.player.networkHandler.sendPacket(update);
            }
        }
        RopeFenceBlock.handleUnbindClick(this.player, this.world, pos);
        ci.cancel();
    }
}
