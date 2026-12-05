// 马赛克瓷砖的客户端接线：染色 provider + 面板接收器。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;

/** 马赛克瓷砖的客户端入口（幂等）。 */
public final class MosaicClient {

    private static boolean initialised;

    private MosaicClient() {
    }

    /**
     * 颜色变了之后，把这块瓷砖所在的区块段排进重建队列。
     *
     * <p>tint 是<b>烘进区块网格</b>的：{@code BlockEntityUpdateS2CPacket} 到客户端只走
     * {@code BlockEntity#readNbt}，原版不会因此重建网格；服务端那边
     * {@code updateListeners(pos, state, state, 3)} 发下来的方块更新，客户端
     * {@code ClientWorld#handleBlockUpdate} → {@code World#setBlockState} 发现 state 是同一个实例，
     * 直接 early-return，也不重建。于是新颜色要等到隔壁方块变化、整段被顺带重烘才“突然出现”
     * ——这就是「放个方块激活一下才显示染色」。
     *
     * <p>{@code scheduleBlockRerenderIfNeeded} 在这里没用（它靠
     * {@code BakedModelManager#shouldRerender(old,new)} 判断，old == new 直接返回 false），
     * 所以用无条件的 {@code scheduleBlockRenders}。
     */
    public static void scheduleRerender(final BlockPos pos) {
        final MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null) {
            return;
        }
        client.world.scheduleBlockRenders(pos.getX(), pos.getY(), pos.getZ());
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
