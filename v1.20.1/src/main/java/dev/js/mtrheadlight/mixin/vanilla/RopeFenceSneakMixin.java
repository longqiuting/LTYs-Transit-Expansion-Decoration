package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.railing.RopeFenceBlocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 手持「隔离栏」节点时取消原版“潜行右键跳过方块交互”的行为，
 * 否则潜行右键节点只会试图放方块、打不开绳索配置面板。
 * 只对隔离栏物品生效，其它物品/方块保持原版。
 */
@Mixin(PlayerEntity.class)
public abstract class RopeFenceSneakMixin {
    @Inject(method = "shouldCancelInteraction", at = @At("HEAD"), cancellable = true)
    private void mtrlte$ropeFenceNoCancel(CallbackInfoReturnable<Boolean> cir) {
        final PlayerEntity self = (PlayerEntity) (Object) this;
        final Item ropeFence = RopeFenceBlocks.item();
        if (ropeFence == null) {
            return;
        }
        final ItemStack main = self.getMainHandStack();
        if (main.isOf(ropeFence) || self.getOffHandStack().isOf(ropeFence)) {
            cir.setReturnValue(false);
        }
    }
}
