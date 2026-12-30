// 镜面捕获期间强制给镜像 target 设置完整视口（对照 Simply Mirrors Plus 的 RenderTargetMixin）。
// 递归的 WorldRenderer#render 里有些分支会用 client.getFramebuffer().beginWrite(false)（不重设视口）：
// 通过 MinecraftClient#getFramebuffer 的 mixin 拿到的是当前镜像 target，如果沿用旧视口（主帧缓冲尺寸）会写错位置。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.mirror.MirrorRenderer;
import net.minecraft.client.gl.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Framebuffer.class)
public abstract class MirrorFramebufferMixin {

    @ModifyVariable(method = "beginWrite", at = @At("HEAD"), argsOnly = true)
    private boolean mtrlte$forceMirrorViewport(boolean setViewport) {
        return setViewport || (Object) this == MirrorRenderer.activeFramebuffer();
    }
}
