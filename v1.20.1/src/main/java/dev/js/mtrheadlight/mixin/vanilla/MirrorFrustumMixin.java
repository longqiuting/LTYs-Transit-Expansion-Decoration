// 镜面反射 × 视锥：捕获期间跳过 Frustum#coverBoxAroundSetPosition（对照 Simply Mirrors Plus 的 FrustumMixin）。
// 原版 setupTerrain 末尾会 applyFrustum(new Frustum(frustum).coverBoxAroundSetPosition(8))：把「相机所在
// 8 格立方体」强行塞进视锥，避免玩家站在方块里时周围区块被剔掉。镜像 pass 里这个立方体是围着镜像眼位
// （镜面后面）的，会把墙后一大片区块算进可见列表；SMP 在倒影里直接不做这一步，这里照做。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.mirror.MirrorRenderer;
import net.minecraft.client.render.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Frustum.class)
public abstract class MirrorFrustumMixin {

    @Inject(method = "coverBoxAroundSetPosition", at = @At("HEAD"), cancellable = true)
    private void mtrlte$noCameraCubeInReflection(int boxSize, CallbackInfoReturnable<Frustum> cir) {
        if (MirrorRenderer.isCapturing()) {
            cir.setReturnValue((Frustum) (Object) this);
        }
    }
}
