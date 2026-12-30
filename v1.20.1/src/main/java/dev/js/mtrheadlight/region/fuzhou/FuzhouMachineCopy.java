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
        if (!player.isAlive() || player.isSpectator() || !pos.isWithinDistance(player.getPos(),8)
                || !player.getWorld().isChunkLoaded(pos)) return;
        if (player.getWorld().getBlockEntity(pos) instanceof dev.js.mtrheadlight.xiamen.ticket.XiamenTicketGateBlockEntity gate) {
            gate.copySettings(player);
            return;
        }
        // 不写死方向：把「同一方块类型的六个相邻格」都试一遍 —— 竖着两格（售票机）和
        // 横着两格（MTR 那些左右分段的方块）都能认到带数据的那一半
        FuzhouMachineBlockEntity machine = null;
        for (final BlockPos candidate : neighbours(player.getWorld(), pos)) {
            if (player.getWorld().getBlockEntity(candidate) instanceof final FuzhouMachineBlockEntity found) {
                machine = found;
                break;
            }
        }
        if (machine == null) {
            copyXiamenMachine(player, pos);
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
        config.putInt("TextColor", machine.ledTextColor());
        config.putString("Text", machine.ledText());
        config.putBoolean("Scroll", machine.ledScroll());
        config.putInt("Align", machine.ledAlign());
        config.putInt("DisplayMode", machine.ledDisplayMode());
        config.putInt("Fit", machine.ledFitMode());
        stack.getOrCreateNbt().put(TAG_CONFIG, config);
        player.sendMessage(Text.translatable("message.mtrlte.mosaic.copied"), true);
    }

    /** 厦门 / 港铁那两台没有方块实体：模式在方块状态 {@code UI} 里。 */
    private static void copyXiamenMachine(final ServerPlayerEntity player, final BlockPos pos) {
        for (final BlockPos candidate : neighbours(player.getWorld(), pos)) {
            final net.minecraft.block.BlockState state = player.getWorld().getBlockState(candidate);
            if (!(state.getBlock() instanceof final dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock block)) {
                continue;
            }
            ItemStack stack = player.getMainHandStack();
            if (!(stack.getItem() instanceof final BlockItem item) || item.getBlock() != block) {
                stack = new ItemStack(block);
                player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND, stack);
            }
            final NbtCompound config = new NbtCompound();
            config.putInt("Mode", block.uiOf(state).ordinal());
            if (player.getWorld().getBlockEntity(candidate)
                    instanceof final dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlockEntity machine
                    && machine.hasScreen()) {
                config.putString("Text", machine.screenText());
                config.putInt("TextColor", machine.screenTextColor());
                config.putBoolean("Scroll", machine.screenScroll());
                config.putInt("Align", machine.screenAlign());
                config.putInt("DisplayMode", machine.screenDisplayMode());
                config.putInt("Fit", machine.screenFitMode());
            }
            stack.getOrCreateNbt().put(TAG_CONFIG, config);
            player.sendMessage(Text.translatable("message.mtrlte.mosaic.copied"), true);
            return;
        }
    }

    /**
     * 点击位置 + 同一方块类型的六邻格。
     *
     * <p>不写死上下：售票机是竖着两格、MTR 的 PIDS / 屏蔽门是横着两格，靠「同类型」判断比靠方向稳。
     */
    private static java.util.List<BlockPos> neighbours(final net.minecraft.world.BlockView world,
                                                       final BlockPos pos) {
        final net.minecraft.block.Block block = world.getBlockState(pos).getBlock();
        final java.util.List<BlockPos> out = new java.util.ArrayList<>();
        out.add(pos);
        for (final net.minecraft.util.math.Direction direction : net.minecraft.util.math.Direction.values()) {
            final BlockPos next = pos.offset(direction);
            if (world.getBlockState(next).getBlock() == block) {
                out.add(next);
            }
        }
        return out;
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
        // 上下两格都要认：方块实体只在上半段，但玩家经常点下半段
        final BlockPos hitPos = hit.getBlockPos();
        if (client.world.getBlockEntity(hitPos) instanceof dev.js.mtrheadlight.xiamen.ticket.XiamenTicketGateBlockEntity gate) {
            if (gate.machineConfig().caps()==0) return false;
            if (!client.player.isCreative() && !client.player.getMainHandStack().isOf(gate.getCachedState().getBlock().asItem())) return false;
            var request=PacketByteBufs.create();
            request.writeBlockPos(hitPos);
            ClientPlayNetworking.send(CHANNEL_COPY,request);
            return true;
        }
        BlockPos machinePos = null;
        for (final BlockPos candidate : neighbours(client.world, hitPos)) {
            final boolean isFuzhou = client.world.getBlockEntity(candidate) instanceof FuzhouMachineBlockEntity;
            final boolean isXiamen = client.world.getBlockState(candidate).getBlock()
                    instanceof dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
            if (isFuzhou || isXiamen) {
                machinePos = candidate;
                break;
            }
        }
        if (machinePos == null) {
            return false;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(machinePos);
        ClientPlayNetworking.send(CHANNEL_COPY, buf);
        return true;
    }
}
