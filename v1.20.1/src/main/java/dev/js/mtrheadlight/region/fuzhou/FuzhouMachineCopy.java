// 售票机的「属性复制」：ctrl+中键把整份配置写进手里那台机器的物品 NBT，放下即沿用。
package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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

/**
 * 售票机的属性复制（ctrl + 中键）。
 *
 * <h2>为什么客户端不自己写 NBT</h2>
 * 客户端改物品 NBT <b>不会同步到服务端</b>，而放置时的 {@code onPlaced} 是在服务端跑的 ——
 * 之前「打上 NBT 但放出来又回默认」就是这个原因。现在客户端只发一个请求，服务端读方块实体、
 * 把配置写进玩家手里的物品。
 */
public final class FuzhouMachineCopy {

    public static final Identifier CHANNEL_COPY = new Identifier("mtrlte", "fuzhou_machine_copy");
    /** 物品 NBT 里存配置的键。 */
    public static final String TAG_CONFIG = "MachineConfig";

    private static boolean registered;

    private FuzhouMachineCopy() {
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
            LteLog.LOGGER.warn("[lte] fuzhou machine copy channel unavailable", t);
        }
    }

    private static void copyToHeldItem(final ServerPlayerEntity player, final BlockPos pos) {
        final BlockEntity entity = player.getWorld().getBlockEntity(pos);
        if (!(entity instanceof final FuzhouMachineBlockEntity machine)) {
            return;
        }
        // 和原版拾取方块一样：手里不是这台机器就先把手里换成它，再打 NBT
        ItemStack stack = player.getMainHandStack();
        if (!(stack.getItem() instanceof final BlockItem item) || item.getBlock() != FuzhouMachines.block()) {
            stack = new ItemStack(FuzhouMachines.block());
            player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, stack);
        }
        final NbtCompound config = new NbtCompound();
        config.putInt("Mode", machine.mode());
        config.putInt("Source", machine.colorSource());
        config.putInt("Custom", machine.customColor());
        config.putInt("Line", machine.lineColor());
        config.putString("Text", machine.ledText());
        config.putBoolean("Scroll", machine.ledScroll());
        stack.getOrCreateNbt().put(TAG_CONFIG, config);
        player.sendMessage(Text.translatable("message.mtrlte.mosaic.copied"), true);
    }

    /** 客户端：ctrl+中键点在售票机上时发请求（由 {@code MinecraftClientPickMixin} 调）。 */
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
        if (!(client.world.getBlockEntity(hit.getBlockPos()) instanceof FuzhouMachineBlockEntity)
                && !(client.world.getBlockEntity(hit.getBlockPos().down()) instanceof FuzhouMachineBlockEntity)) {
            return false;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(client.world.getBlockEntity(hit.getBlockPos()) instanceof FuzhouMachineBlockEntity
                ? hit.getBlockPos() : hit.getBlockPos().down());
        ClientPlayNetworking.send(CHANNEL_COPY, buf);
        return true;
    }
}
