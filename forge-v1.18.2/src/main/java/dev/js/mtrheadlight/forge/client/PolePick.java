package dev.js.mtrheadlight.forge.client;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Ctrl + 中键复制柱子属性。
 *
 * <p>Fabric 侧由 {@code MinecraftClientPickMixin} 拦 {@code doItemPick}；Forge 旧三版（1.18.2/1.19.2/1.19.4）
 * 没有对应的 pick 事件，这里用 {@link InputEvent.RawMouseEvent} 在按键分发之前拦中键：
 * ctrl 按下且 {@code PoleClient#tryCopyProperties} 命中柱子时取消事件，避免原版拾取方块再覆盖一次。
 */
public final class PolePick {

    private static boolean failed;

    private PolePick() {
    }

    @SubscribeEvent
    public static void onRawMouse(final InputEvent.RawMouseEvent event) {
        if (event.getAction() != GLFW.GLFW_PRESS || event.getButton() != GLFW.GLFW_MOUSE_BUTTON_MIDDLE) {
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        dev.js.mtrheadlight.LteLog.LOGGER.info("[lte] pole pick probe: ctrl={} screen={} hit={} held={}", Screen.hasControlDown(), client.screen != null, client.hitResult, client.player == null ? "noplayer" : client.player.getMainHandItem().getItem().getRegistryName());
        if (client.screen != null || !Screen.hasControlDown()) {
            return;
        }
        try {
            if (dev.js.mtrheadlight.pole.PoleClient.tryCopyProperties(client)) {
                event.setCanceled(true);
            }
        } catch (final Throwable t) {
            if (!failed) {
                failed = true;
                LteLog.LOGGER.error("[lte] pole property copy failed", t);
            }
        }
    }
}
