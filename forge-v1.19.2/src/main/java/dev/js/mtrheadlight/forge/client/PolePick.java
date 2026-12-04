package dev.js.mtrheadlight.forge.client;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Ctrl + 中键复制柱子属性（1.19.x 版）。
 *
 * <p>Fabric 侧由 {@code MinecraftClientPickMixin} 拦 {@code doItemPick}；Forge 1.19.x 有
 * {@link InputEvent.InteractionKeyMappingTriggered}（1.19.2 起才有 {@code isPickBlock()}），
 * 在按键映射分发前拦下「拾取方块」这一路。
 */
public final class PolePick {

    private static boolean failed;

    private PolePick() {
    }

    @SubscribeEvent
    public static void onInteractionKey(final InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isPickBlock() || !Screen.hasControlDown()) {
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        if (client.screen != null) {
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
