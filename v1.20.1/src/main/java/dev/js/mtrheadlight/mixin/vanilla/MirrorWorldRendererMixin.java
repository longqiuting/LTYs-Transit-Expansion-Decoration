// 镜面反射钩子：挂在原版 WorldRenderer#render 的 TAIL（以及实体循环结束点）——
//   TAIL：主画面画完后，先选镜面平面并把每个平面的镜像 pass 捕获进各自的全分辨率 target
//         （按平面裁剪，见 MirrorEngine），再合成到镜面平面上的镜子，最后给没有反射的镜子画不透明玻璃回退
//         （见 MirrorRenderer#onWorldRenderTail）；
//   实体循环结束（render 里 immediate.draw(RenderLayer.getEntitySolid(...)) 那一下）：
//         通知 MirrorRenderer 关闭"第三人称语义"阶段标记（MTR 的列车偏移要读 isThirdPerson()）。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
//
// 为什么捕获放 TAIL 而不是 HEAD：Fabric API 的 WorldRendererMixin 在整次 render 里共用一个
// WorldRenderContext；在 HEAD 做嵌套 render 会把它覆盖成镜像相机/镜像矩阵，主视角后续的
// AFTER_ENTITIES 等事件就会拿到镜像参数（MTR 主视角列车会被画歪）。放 TAIL 时主 pass 的事件都已
// 用主视角参数派发完；本 mixin priority = 2000，保证排在 Fabric 的 END（priority 1000）之后。
// 开 Iris 光影时 TAIL 里跳过捕获（不碰光影管线），只画不透明玻璃回退。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.mirror.MirrorRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// priority = 2000：Mixin 按 priority 升序应用，数值大的排后（与 Fabric API WorldRendererMixin 的默认
// 1000 相比，我们的 TAIL 在它的 END 事件之后执行，嵌套 render 覆盖 Fabric 共享 WorldRenderContext 时
// 不会再影响任何主视角事件）。即便顺序相反，主 pass 的 START/AFTER_SETUP/AFTER_ENTITIES 等也早已
// 在 TAIL 之前用主视角参数派发完毕，同样不受影响。
@Mixin(value = WorldRenderer.class, priority = 2000)
public abstract class MirrorWorldRendererMixin {

    @Inject(method = "render", at = @At("TAIL"))
    private void mtrlte$afterWorldRender(MatrixStack matrices, float tickDelta, long limitTime,
                                         boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                         LightmapTextureManager lightmapTextureManager, Matrix4f projectionMatrix,
                                         CallbackInfo ci) {
        try {
            MirrorRenderer.onWorldRenderTail((WorldRenderer) (Object) this, matrices, tickDelta, limitTime,
                    camera, gameRenderer, lightmapTextureManager, projectionMatrix);
        } catch (Throwable ignored) {
            // MirrorRenderer 自己会记录并禁用；这里只兜底。
        }
    }

    /**
     * 实体循环结束点：WorldRenderer#render 里紧跟在实体循环之后的
     * {@code immediate.draw(RenderLayer.getEntitySolid(BLOCK_ATLAS_TEXTURE))}。
     * 从这里起虚拟相机 isThirdPerson() 返回 false（MTR 的 TrainRendererBase 在 AFTER_ENTITIES 回调里
     * 读它来决定列车偏移用玩家眼位还是相机位置；用玩家眼位会把列车画歪）。
     */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/RenderLayer;getEntitySolid(Lnet/minecraft/util/Identifier;)Lnet/minecraft/client/render/RenderLayer;"))
    private void mtrlte$entityPhaseEnd(MatrixStack matrices, float tickDelta, long limitTime,
                                       boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
                                       LightmapTextureManager lightmapTextureManager, Matrix4f projectionMatrix,
                                       CallbackInfo ci) {
        try {
            MirrorRenderer.onEntityPhaseEnd();
        } catch (Throwable ignored) {
            // 兜底。
        }
    }
}
