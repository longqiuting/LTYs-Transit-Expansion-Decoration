// 马赛克瓷砖的客户端接线：染色 provider + 面板接收器。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.MinecraftClient;

/** 马赛克瓷砖的客户端入口（幂等）。 */
public final class MosaicClient {

    private static boolean initialised;

    private MosaicClient() {
    }

    public static void init() {
        if (initialised) {
            return;
        }
        initialised = true;

        // 每个 tintindex = 一块小瓷砖，颜色从方块实体里取；没染过返回 -1（= 用贴图原色）
        try {
            ColorProviderRegistry.BLOCK.register((state, world, pos, tintIndex) -> {
                if (world == null || pos == null) {
                    return -1;
                }
                if (world.getBlockEntity(pos) instanceof final MosaicTileBlockEntity mosaic) {
                    final int rgb = mosaic.colorOf(tintIndex);
                    return rgb == 0 ? -1 : rgb;
                }
                return -1;
            }, HkMosaicTiles.block());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic colour provider unavailable", t);
        }

        // 1.19.4 本批次不带马赛克配置界面（MosaicScreen 未移植）：OPEN 包照收，只读干净不弹窗。
        try {
            ClientPlayNetworking.registerGlobalReceiver(MosaicNet.CHANNEL_OPEN,
                    (client, handler, buf, responseSender) -> {
                        // 把包体读完，免得半包留在缓冲区里（服务端照旧发，只是这边没有界面）。
                        buf.readBlockPos();
                        for (int i = 0; i < MosaicTileBlockEntity.TILES; i++) {
                            buf.readInt();
                        }
                        LteLog.LOGGER.debug("[lte] mosaic panel not available on 1.19.4 yet");
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic panel unavailable on the client", t);
        }
    }
}
