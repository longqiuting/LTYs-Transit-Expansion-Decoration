// 马赛克瓷砖的客户端接线：面板接收器 + 逐格 tint 取值。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 马赛克瓷砖的客户端入口（幂等）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code MosaicClient.java} 一一对应）：
 * {@code ClientPlayNetworking.registerGlobalReceiver} → {@link Net#registerClient}，
 * {@code MinecraftClient.setScreen} → {@code Minecraft#setScreen}。
 *
 * <p>染色 provider 这一步在 Forge 侧不能直接调 {@code ColorProviderRegistry}：
 * 必须挂 {@code RegisterColorHandlersEvent.Block}，所以真正注册在
 * {@code dev.js.mtrheadlight.forge.client.RegionForgeClient} 里，本类只提供
 * {@link #tint} 这个纯函数（每帧每面都会被问，只读方块实体里的数组）。
 */
public final class MosaicClient {

    private static boolean initialised;

    private MosaicClient() {
    }

    public static void init() {
        if (initialised) {
            return;
        }
        initialised = true;

        try {
            Net.registerClient(MosaicNet.CHANNEL_OPEN, (client, buf) -> {
                final BlockPos pos = buf.readBlockPos();
                final int[] colors = new int[MosaicTileBlockEntity.TILES];
                for (int i = 0; i < colors.length; i++) {
                    colors[i] = buf.readInt();
                }
                client.execute(() -> client.setScreen(new MosaicScreen(pos, colors)));
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic panel unavailable on the client", t);
        }
    }

    /**
     * 每个 tintindex = 一块小瓷砖，颜色从方块实体里取；没染过返回 {@code -1}（= 用贴图原色）。
     *
     * <p>签名与 Forge 的 {@code BlockColor} 一致，注册处直接引用本方法。
     */
    public static int tint(final BlockState state, final BlockAndTintGetter level,
                           final BlockPos pos, final int tintIndex) {
        if (level == null || pos == null) {
            return -1;
        }
        final BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof final MosaicTileBlockEntity mosaic) {
            final int rgb = mosaic.colorOf(tintIndex);
            return rgb == 0 ? -1 : rgb;
        }
        return -1;
    }
}
