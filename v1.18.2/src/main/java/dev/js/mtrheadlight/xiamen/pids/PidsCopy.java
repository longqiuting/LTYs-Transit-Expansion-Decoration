// 厦门 PIDS 的「复制已选广告」：ctrl+中键抄一份，放下即沿用（和天津地铁 PIDS 同一套交互）。
package dev.js.mtrheadlight.xiamen.pids;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * PIDS 的广告配置复制（ctrl + 中键）。
 *
 * <h2>复制的是什么</h2>
 * 这块屏「勾选了的广告分类」（{@code xiamen_ad_categories}）—— 也就是玩家在广告页里挑出来、
 * 正在播的那一组，和天津地铁 PIDS 的复制语义一致。
 *
 * <h2>为什么按「同类型邻格」找另一半</h2>
 * MTR 的横向 PIDS 是<b>左右两半</b>（不是上下），只有一半存数据；点哪一半都要能找到带数据的那块。
 */
public final class PidsCopy {

    public static final Identifier CHANNEL_COPY = new Identifier("mtrlte", "pids_copy");
    /** 物品 NBT 里存广告分类的键。 */
    public static final String TAG_CATEGORIES = "PidsAdCategories";
    /** 物品 NBT 里存「单张广告」图片 id 的键（和分类互斥）。 */
    public static final String TAG_AD_IMAGE = "PidsAdImage";

    private static boolean registered;

    private PidsCopy() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_COPY,
                    (server, player, handler, buf, responseSender) -> {
                        final BlockPos pos = buf.readBlockPos();
                        server.execute(() -> copyToHeldItem(player, pos));
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] pids copy channel unavailable", t);
        }
    }

    private static void copyToHeldItem(final ServerPlayerEntity player, final BlockPos pos) {
        for (final BlockPos candidate : candidates(player.getWorld(), pos)) {
            final BlockEntity entity = player.getWorld().getBlockEntity(candidate);
            if (!(entity instanceof final PidsXiamenBlockEntity pids)) {
                continue;
            }
            final BlockState state = player.getWorld().getBlockState(candidate);
            ItemStack stack = player.getMainHandStack();
            if (!(stack.getItem() instanceof final BlockItem item)
                    || item.getBlock() != state.getBlock()) {
                stack = new ItemStack(state.getBlock());
                player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, stack);
            }
            final NbtCompound nbt = stack.getOrCreateNbt();
            final String image = pids.getAdImage();
            if (image != null && !image.isBlank()) {
                // 单张配置：只带图片，不带分类（两者互斥）
                nbt.putString(TAG_AD_IMAGE, image);
                nbt.remove(TAG_CATEGORIES);
            } else {
                nbt.remove(TAG_AD_IMAGE);
                nbt.putLongArray(TAG_CATEGORIES, pids.getAdCategories());
            }
            player.sendMessage(new net.minecraft.text.TranslatableText("message.mtrlte.pids.copied"), true);
            return;
        }
    }

    /** 点击位置 + 同方块的四个水平邻格（PIDS 是左右两半）。 */
    private static java.util.List<BlockPos> candidates(final net.minecraft.world.BlockView world,
                                                       final BlockPos pos) {
        final java.util.List<BlockPos> out = new java.util.ArrayList<>();
        out.add(pos);
        final var block = world.getBlockState(pos).getBlock();
        for (final Direction direction : Direction.values()) {
            final BlockPos next = pos.offset(direction);
            if (world.getBlockState(next).getBlock() == block) {
                out.add(next);
            }
        }
        return out;
    }

    /** 放置时把物品里的广告分类套到这一对屏上（两半都写，谁存数据谁生效）。 */
    public static void applyOnPlace(final net.minecraft.world.World world, final BlockPos pos,
                                    final ItemStack stack) {
        final NbtCompound nbt = stack.getNbt();
        if (nbt == null || (!nbt.contains(TAG_CATEGORIES) && !nbt.contains(TAG_AD_IMAGE))) {
            return;
        }
        final String image = nbt.contains(TAG_AD_IMAGE) ? nbt.getString(TAG_AD_IMAGE) : "";
        final long[] ids = nbt.getLongArray(TAG_CATEGORIES);
        for (final BlockPos candidate : candidates(world, pos)) {
            if (world.getBlockEntity(candidate) instanceof final PidsXiamenBlockEntity pids) {
                if (image != null && !image.isBlank()) {
                    pids.setAdImage(image);
                } else {
                    pids.setAdCategories(ids);
                }
                try {
                    pids.syncData();
                } catch (final Throwable t) {
                    LteLog.LOGGER.debug("[lte] pids copy: could not sync", t);
                }
            }
        }
    }

    /** 客户端：ctrl+中键点在 PIDS 上时发请求（由 {@code MinecraftClientPickMixin} 调）。 */
    public static boolean tryCopy(final MinecraftClient client) {
        if (client == null || client.player == null || client.world == null) {
            return false;
        }
        if (!net.minecraft.client.gui.screen.Screen.hasControlDown()) {
            return false;
        }
        final HitResult target = client.crosshairTarget;
        if (!(target instanceof final BlockHitResult hit) || target.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        if (!(client.world.getBlockState(hit.getBlockPos()).getBlock() instanceof PidsXiamenBlock)) {
            return false;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(hit.getBlockPos());
        ClientPlayNetworking.send(CHANNEL_COPY, buf);
        return true;
    }
}
