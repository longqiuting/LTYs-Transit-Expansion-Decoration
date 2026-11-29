// 马赛克瓷砖的网络层：S2C 打开面板（带 384 个颜色）、C2S 提交改动。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** 面板协议：打开带全部颜色，保存只发改动过的瓷砖。 */
public final class MosaicNet {

    public static final Identifier CHANNEL_OPEN = new Identifier("mtrlte", "mosaic_open");
    public static final Identifier CHANNEL_SAVE = new Identifier("mtrlte", "mosaic_save");

    private static boolean registered;

    private MosaicNet() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_SAVE,
                    (server, player, handler, buf, responseSender) -> {
                        final BlockPos pos = buf.readBlockPos();
                        final int count = Math.min(buf.readVarInt(), MosaicTileBlockEntity.TILES);
                        final int[] indices = new int[count];
                        final int[] rgb = new int[count];
                        for (int i = 0; i < count; i++) {
                            indices[i] = buf.readVarInt();
                            rgb[i] = buf.readInt();
                        }
                        server.execute(() -> {
                            final BlockEntity entity = player.getWorld().getBlockEntity(pos);
                            if (entity instanceof final MosaicTileBlockEntity mosaic) {
                                mosaic.apply(indices, rgb);
                            }
                        });
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic channel unavailable", t);
        }
    }

    /** 打开面板（服务端调用）：把整块 384 个颜色一起发过去，客户端只做本地预览。 */
    public static void open(final ServerPlayerEntity player, final BlockPos pos) {
        try {
            final BlockEntity entity = player.getWorld().getBlockEntity(pos);
            if (!(entity instanceof final MosaicTileBlockEntity mosaic)) {
                return;
            }
            final PacketByteBuf buf = PacketByteBufs.create();
            buf.writeBlockPos(pos);
            for (int i = 0; i < MosaicTileBlockEntity.TILES; i++) {
                buf.writeInt(mosaic.colorOf(i));
            }
            ServerPlayNetworking.send(player, CHANNEL_OPEN, buf);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic panel could not open at {}", pos, t);
        }
    }
}
