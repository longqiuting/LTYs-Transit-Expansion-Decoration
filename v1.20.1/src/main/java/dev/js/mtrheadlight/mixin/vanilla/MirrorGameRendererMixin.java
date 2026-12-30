// 镜面反射 × GameRenderer：镜像捕获期间让 GameRenderer#getCamera 返回镜像虚拟相机。
// 只在客户端加载（mtrlte.vanilla.mixins.json 的 client 列表）。
package dev.js.mtrheadlight.mixin.vanilla;

import dev.js.mtrheadlight.client.mirror.MirrorRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code getCamera()}：镜像 pass 里让按 {@code gameRenderer.getCamera()} 取景的渲染器
 * （部分实体 / 方块实体渲染器、按相机位置算雾/朝向的代码）也拿到镜像相机
 * （镜像眼点 + 反射后的朝向），而不是主相机。
 * 只在捕获窗口内替换（{@link MirrorRenderer#captureCameras()} 非 null），其余时间放行原版逻辑。
 *
 * <p>YSM 的 Molang 表达式（rotation_to_camera / distance_from_camera）会读 getCamera()，而且是在
 * YSM 自己的 Worker 线程上求值；所以这里只做<b>一次</b> volatile 读拿到不可变快照
 * （同一次捕获窗口的 mirror + main 相机，见 {@link MirrorRenderer.CaptureCameras}），再从快照里选，
 * 不会出现「读 mirror 时窗口还在、读 main 时窗口已结束」这种跨窗口撕裂，也不会让 YSM 越过窗口拿到镜像相机。
 * 选主相机的原因与 Simply Mirrors 非光影路径一致：给它镜像相机会让头部/眼睛/嘴等按相机朝向摆的部件
 * 转错方向，在镜中看起来就是面错位。
 */
@Mixin(GameRenderer.class)
public abstract class MirrorGameRendererMixin {

    @Inject(method = "getCamera", at = @At("HEAD"), cancellable = true)
    private void mtrlte$useMirrorCamera(CallbackInfoReturnable<Camera> cir) {
        // 一次 volatile 读就是整个捕获窗口快照；非捕获期直接放行（不做栈回溯）。
        MirrorRenderer.CaptureCameras window = MirrorRenderer.captureCameras();
        if (window == null) {
            return;
        }
        if (calledFromYsm()) {
            Camera main = window.main();
            if (main != null) {
                cir.setReturnValue(main);
                return;
            }
        }
        Camera mirror = window.mirror();
        if (mirror != null) {
            cir.setReturnValue(mirror);
        }
    }

    private static boolean calledFromYsm() {
        final StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        for (final StackTraceElement e : stack) {
            if (e.getClassName().startsWith("com.elfmcys.yesstevemodel")) {
                return true;
            }
        }
        return false;
    }
}
