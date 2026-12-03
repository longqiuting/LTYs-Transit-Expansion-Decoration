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
    /** ctrl+中键复制：服务端把这块瓷砖的配色写进玩家手里的物品 NBT。 */
    public static final Identifier CHANNEL_COPY_ITEM = new Identifier("mtrlte", "mosaic_copy_item");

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
        try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_COPY_ITEM,
                    (server, player, handler, buf, responseSender) -> {
                        final BlockPos pos = buf.readBlockPos();
                        server.execute(() -> {
                            if (!(player.getWorld().getBlockEntity(pos) instanceof final MosaicTileBlockEntity mosaic)) {
                                return;
                            }
                            // 手里不是瓷砖：先把主手换成瓷砖（等同原版拾取方块）
                            net.minecraft.item.ItemStack stack = player.getMainHandStack();
                            if (!(stack.getItem() instanceof final net.minecraft.item.BlockItem item)
                                    || item.getBlock() != HkMosaicTiles.block()) {
                                stack = new net.minecraft.item.ItemStack(HkMosaicTiles.block());
                                player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, stack);
                            }
                            final int[] data = new int[MosaicTileBlockEntity.TILES];
                            for (int i = 0; i < data.length; i++) {
                                data[i] = mosaic.colorOf(i);
                            }
                            stack.getOrCreateNbt().putIntArray(MosaicClipboard.TAG_ITEM_COLORS, data);
                            player.sendMessage(new net.minecraft.text.TranslatableText(
                                    "message.mtrlte.mosaic.copied"), true);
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
