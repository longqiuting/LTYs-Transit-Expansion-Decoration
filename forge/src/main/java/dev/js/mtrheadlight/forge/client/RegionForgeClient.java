// 地区模块（港铁马赛克瓷砖 / 福州售票机）在 Forge 客户端的挂点。
//
// 与 Fabric 侧一一对应，但用的是 Forge 的事件而不是 mixin：
//   1) RegisterColorHandlersEvent.Block —— 马赛克瓷砖的逐格 tint（Fabric 是 ColorProviderRegistry.BLOCK）；
//   2) InputEvent.InteractionKeyMappingTriggered —— ctrl+中键复制属性
//      （Fabric 侧是 MinecraftClientPickMixin 拦 doItemPick）。Forge 在 Minecraft#pickBlock 之前
//      就 post 这个事件，取消它等于跳过原版拾取，所以不需要 mixin；
//   3) ClientTickEvent —— LED 点阵贴图的过期回收；
//   4) 断线回调 —— LED 贴图 / 终点站色缓存整表清空。
package dev.js.mtrheadlight.forge.client;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.region.fuzhou.FuzhouLedTextures;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachineCopy;
import dev.js.mtrheadlight.region.hk.DestinationColors;
import dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer;
import dev.js.mtrheadlight.region.hk.HkMosaicTiles;
import dev.js.mtrheadlight.region.hk.MosaicClient;
import dev.js.mtrheadlight.region.hk.MosaicClipboard;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

/** 香港 / 福州两个地区模块的客户端接线。 */
public final class RegionForgeClient {

    private RegionForgeClient() {
    }

    public static void init(final IEventBus modBus) {
        modBus.addListener(EventPriority.NORMAL, RegionForgeClient::onRegisterBlockColours);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(RegionForgeClient::onInteractionKey);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(RegionForgeClient::onClientTick);
        Net.onDisconnect(RegionForgeClient::clearCaches);
    }

    /** 马赛克瓷砖：每个 tintindex = 一块小瓷砖，颜色从方块实体里取。 */
    private static void onRegisterBlockColours(final RegisterColorHandlersEvent.Block event) {
        try {
            final Block block = HkMosaicTiles.block();
            if (block != null) {
                event.getBlockColors().register(MosaicClient::tint, block);
                LteLog.LOGGER.info("[lte] mosaic tile tint provider registered");
            }
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic colour provider unavailable", t);
        }
    }

    /**
     * ctrl + 中键。
     *
     * <p>只在真的接管了这次拾取时取消事件 —— 其余情况一律原样放行，保持原版拾取。
     */
    private static void onInteractionKey(final InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isPickBlock()) {
            return;
        }
        final Minecraft client = Minecraft.getInstance();
        try {
            if (FuzhouMachineCopy.tryCopy(client)) {
                event.setCanceled(true);
                return;
            }
            if (MosaicClipboard.tryCopy(client)) {
                event.setCanceled(true);
            }
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] ctrl+pick copy failed", t);
        }
    }

    /** LED 点阵贴图：每 tick 顺手回收过期的那几张（真实回收在 sweep 里做节流）。 */
    private static void onClientTick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            FuzhouLedTextures.sweep();
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] led texture sweep failed", t);
        }
    }

    /** 断线 / 换存档：动态贴图与颜色缓存整表释放。 */
    private static void clearCaches() {
        try {
            FuzhouLedTextures.clear();
            DestinationColors.clear();
            HkDestinationLightRenderer.clear();
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] client cache clear failed", t);
        }
    }
}
