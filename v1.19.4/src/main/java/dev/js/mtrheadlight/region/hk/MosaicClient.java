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

        // 马赛克配置界面：服务端发 OPEN，这里回主线程 setScreen。
        try {
            ClientPlayNetworking.registerGlobalReceiver(MosaicNet.CHANNEL_OPEN,
                    (client, handler, buf, responseSender) -> {
                        final var pos = buf.readBlockPos();
                        final int[] colors = new int[MosaicTileBlockEntity.TILES];
                        for (int i = 0; i < colors.length; i++) {
                            colors[i] = buf.readInt();
                        }
                        client.execute(() -> MinecraftClient.getInstance().setScreen(
                                new MosaicScreen(pos, colors)));
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic panel unavailable on the client", t);
        }
    }
}
