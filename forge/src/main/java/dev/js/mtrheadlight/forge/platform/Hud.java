package dev.js.mtrheadlight.forge.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;

/**
 * 客户端 HUD 渲染 shim：Fabric {@code HudRenderCallback} → Forge 的
 * {@code RegisterGuiOverlaysEvent}（每条回调注册成一个独立的顶层 overlay，
 * 每帧只画一次，等价于 Fabric 的 {@code EVENT}）。
 *
 * <p>监听器在客户端初始化时排队，overlay 本身在事件触发时就位；
 * 渲染时动态遍历队列，所以顺序无关。
 */
public final class Hud {

    @FunctionalInterface
    public interface Renderer {
        void render(GuiGraphics graphics, float tickDelta);
    }

    private static final List<Renderer> RENDERERS = new ArrayList<>();

    private Hud() {
    }

    public static void register(Renderer renderer) {
        if (renderer != null) {
            RENDERERS.add(renderer);
        }
    }

    /** mod 总线监听器（{@code ClientBootstrap} 挂 {@code RegisterGuiOverlaysEvent}）。 */
    public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("mtrlte_hud", (gui, graphics, partialTick, screenWidth, screenHeight) -> {
            if (RENDERERS.isEmpty()) {
                return;
            }
            for (Renderer renderer : RENDERERS) {
                try {
                    renderer.render(graphics, partialTick);
                } catch (Throwable ignored) {
                }
            }
        });
    }
}
