// Forge 侧的「ctrl+中键复制属性」挂点（1.19.2）。
//
// Fabric 树用 mixin 拦 MinecraftClient#doItemPick（mixin/mtr/MinecraftClientPickMixin）；
// Forge 在 Minecraft#pickBlock 之前就 post InputEvent.InteractionKeyMappingTriggered，
// 取消它等于跳过原版拾取 —— 所以 Forge 侧不需要那个 mixin，改挂事件即可。
// 因此 mtrlte.forge.mixins.json 里没有列出 MinecraftClientPickMixin。
package dev.js.mtrheadlight.forge.client;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachineCopy;
import dev.js.mtrheadlight.region.hk.MosaicClipboard;
import dev.js.mtrheadlight.xiamen.pids.PidsCopy;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.common.MinecraftForge;

/** ctrl+中键：福州售票机 / 厦门 PIDS / 香港马赛克瓷砖 的属性复制。 */
public final class ForgeClient {

    private ForgeClient() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.addListener(ForgeClient::onInteractionKey);
    }

    private static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isPickBlock()) {
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        try {
            if (FuzhouMachineCopy.tryCopy(client)) {
                event.setCanceled(true);
                return;
            }
            if (PidsCopy.tryCopy(client)) {
                event.setCanceled(true);
                return;
            }
            if (MosaicClipboard.tryCopy(client)) {
                event.setCanceled(true);
            }
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] ctrl+pick copy failed", t);
        }
    }
}
