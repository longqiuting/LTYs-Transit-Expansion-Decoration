// 马赛克瓷砖的网络层：S2C 打开面板（带 384 个颜色）、C2S 提交改动 + ctrl+中键复制。
package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 面板协议：打开带全部颜色，保存只发改动过的瓷砖。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code MosaicNet.java} 一一对应）：
 * {@code ServerPlayNetworking.registerGlobalReceiver/send} + {@code PacketByteBufs.create}
 * → {@link Net#registerServer} / {@link Net#send} / {@link Net#buf}；
 * {@code ServerPlayerEntity} → {@link ServerPlayer}，{@code getWorld} → {@code level()}，
 * {@code getOrCreateNbt} → {@code getOrCreateTag}，{@code sendMessage} → {@code displayClientMessage}。
 */
public final class MosaicNet {

    public static final ResourceLocation CHANNEL_OPEN = new ResourceLocation("mtrlte", "mosaic_open");
    public static final ResourceLocation CHANNEL_SAVE = new ResourceLocation("mtrlte", "mosaic_save");
    /** ctrl+中键复制：服务端把这块瓷砖的配色写进玩家手里的物品 NBT。 */
    public static final ResourceLocation CHANNEL_COPY_ITEM = new ResourceLocation("mtrlte", "mosaic_copy_item");

    private static boolean registered;

    private MosaicNet() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            Net.registerServer(CHANNEL_SAVE, (server, player, buf) -> {
                final BlockPos pos = buf.readBlockPos();
                final int count = Math.min(buf.readVarInt(), MosaicTileBlockEntity.TILES);
                final int[] indices = new int[count];
                final int[] rgb = new int[count];
                for (int i = 0; i < count; i++) {
                    indices[i] = buf.readVarInt();
                    rgb[i] = buf.readInt();
                }
                server.execute(() -> {
                    final BlockEntity entity = player.level().getBlockEntity(pos);
                    if (entity instanceof final MosaicTileBlockEntity mosaic) {
                        mosaic.apply(indices, rgb);
                    }
                });
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic channel unavailable", t);
        }
        try {
            Net.registerServer(CHANNEL_COPY_ITEM, (server, player, buf) -> {
                final BlockPos pos = buf.readBlockPos();
                server.execute(() -> {
                    if (!(player.level().getBlockEntity(pos) instanceof final MosaicTileBlockEntity mosaic)) {
                        return;
                    }
                    // 手里不是瓷砖：先把主手换成瓷砖（等同原版拾取方块）
                    ItemStack stack = player.getMainHandItem();
                    if (!(stack.getItem() instanceof final BlockItem item)
                            || item.getBlock() != HkMosaicTiles.block()) {
                        stack = new ItemStack(HkMosaicTiles.block());
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    }
                    final int[] data = new int[MosaicTileBlockEntity.TILES];
                    for (int i = 0; i < data.length; i++) {
                        data[i] = mosaic.colorOf(i);
                    }
                    stack.getOrCreateTag().putIntArray(MosaicClipboard.TAG_ITEM_COLORS, data);
                    player.displayClientMessage(Component.translatable(
                            "message.mtrlte.mosaic.copied"), true);
                });
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic channel unavailable", t);
        }
    }

    /** 打开面板（服务端调用）：把整块 384 个颜色一起发过去，客户端只做本地预览。 */
    public static void open(final ServerPlayer player, final BlockPos pos) {
        try {
            final BlockEntity entity = player.level().getBlockEntity(pos);
            if (!(entity instanceof final MosaicTileBlockEntity mosaic)) {
                return;
            }
            final FriendlyByteBuf buf = Net.buf();
            buf.writeBlockPos(pos);
            for (int i = 0; i < MosaicTileBlockEntity.TILES; i++) {
                buf.writeInt(mosaic.colorOf(i));
            }
            Net.send(player, CHANNEL_OPEN, buf);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] mosaic panel could not open at {}", pos, t);
        }
    }
}
