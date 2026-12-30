// 镜像捕获期间把 GameOptions#getPerspective 报成第三人称（THIRD_PERSON_BACK）。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.mirror.MirrorRenderer;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code GameOptions#getPerspective()}：镜像 pass 进行中（{@link MirrorRenderer#isCapturing()}）一律回答
 * {@link Perspective#THIRD_PERSON_BACK}，其余时间放行原版逻辑。
 *
 * <p><b>为什么需要它</b>：镜像虚拟相机 {@code Camera.update(..., thirdPerson = true, ...)} 是「第三人称」语义
 * （WorldRenderer 的实体循环靠它不跳过相机实体），但 {@code options.getPerspective()} 读的仍是玩家主视角。
 * YSM 的 Molang 变量 {@code query.is_first_person} 对「本机玩家」返回的是主视角（第一人称时为 true），
 * 对其他玩家/实体（镜像里的分身）一律返回 THIRD_PERSON_FRONT（= false）。于是同一个模型：
 * <ul>
 *   <li>分身：is_first_person = false → 正常站姿，镜子里反射正确；</li>
 *   <li>玩家本体：is_first_person = true → 模型切到第一人称专用 Molang（藏/移位头部等），
 *       从镜子的第三人称视角看过去就是脸部/头部部件错位、崩坏。</li>
 * </ul>
 * 镜像 pass 本身就是第三人称视角，这里如实报告「不是第一人称」，玩家本体与分身走同一套模型姿态。
 * 只在捕获窗口内生效，主视角的 HUD / 手持物 / 瞄准逻辑完全不受影响。
 */
@Mixin(GameOptions.class)
public abstract class MirrorGameOptionsMixin {

    @Inject(method = "getPerspective", at = @At("HEAD"), cancellable = true)
    private void mtrlte$thirdPersonDuringMirror(CallbackInfoReturnable<Perspective> cir) {
        if (MirrorRenderer.isCapturing()) {
            cir.setReturnValue(Perspective.THIRD_PERSON_BACK);
        }
    }
}
