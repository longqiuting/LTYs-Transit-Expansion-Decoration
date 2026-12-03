// 1.18.2 兼容层：1.20 才有 Screen#enableScissor / #disableScissor（屏幕坐标，左上原点）。
// 1.18.2 只有 com.mojang.blaze3d.systems.RenderSystem，坐标是帧缓冲像素、左下原点，
// 所以要按界面缩放换算一遍。
package dev.js.mtrheadlight.compat;

import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

public final class Scissors {

    private Scissors() {
    }

    /** 裁一块屏幕坐标（GUI 像素）的区域：x1,y1 左上，x2,y2 右下。 */
    public static void enable(final MinecraftClient client, final int x1, final int y1,
                              final int x2, final int y2) {
        final Window window = client.getWindow();
        final double scale = window.getScaleFactor();
        final int framebufferHeight = window.getFramebufferHeight();
        RenderSystem.enableScissor((int) (x1 * scale),
                (int) (framebufferHeight - y2 * scale),
                (int) ((x2 - x1) * scale),
                (int) ((y2 - y1) * scale));
    }

    public static void disable() {
        RenderSystem.disableScissor();
    }
}
