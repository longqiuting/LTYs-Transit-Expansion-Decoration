// 捕获镜像画面期间把 MinecraftClient#getFramebuffer 重定向到当前平面的镜像 target（SMP 的 redirect）。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.mirror.MirrorRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code MinecraftClient#getFramebuffer()} 的 HEAD 注入：镜像捕获期间（由
 * {@link MirrorRenderer#activeFramebuffer()} 标记）返回镜像 target，其余时间一律放行原版逻辑。
 * 这样递归调用 {@code WorldRenderer#render} 时，内部那些走 {@code client.getFramebuffer()}
 * 的分支（fabulous 图形模式的实体/半透明子 FBO 等）也会写进镜像 target，而不是污染主画面。
 */
@Mixin(MinecraftClient.class)
public abstract class MirrorMinecraftClientMixin {

    @Inject(method = "getFramebuffer", at = @At("HEAD"), cancellable = true)
    private void mtrlte$useMirrorFramebuffer(CallbackInfoReturnable<Framebuffer> cir) {
        Framebuffer mirror = MirrorRenderer.activeFramebuffer();
        if (mirror != null) {
            cir.setReturnValue(mirror);
        }
    }
}
