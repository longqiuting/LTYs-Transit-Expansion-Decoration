// 售票机的「属性复制」：ctrl+中键把整份配置写进手里那台机器的物品 NBT，放下即沿用。
package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 售票机的属性复制（ctrl + 中键）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code FuzhouMachineCopy.java} 一一对应）：
 * {@code ServerPlayNetworking} / {@code ClientPlayNetworking} / {@code PacketByteBufs}
 * → {@link Net#registerServer} / {@link Net#sendToServer} / {@link Net#buf}；
 * {@code MinecraftClient} → {@link Minecraft}，{@code getWorld()} → {@code level()}，
 * {@code getMainHandStack} → {@code getMainHandItem}，{@code sendMessage} → {@code displayClientMessage}。
 *
 * <h2>为什么客户端不自己写 NBT</h2>
 * 客户端改物品 NBT <b>不会同步到服务端</b>，而放置时的 {@code setPlacedBy} 是在服务端跑的 ——
 * 之前「打上 NBT 但放出来又回默认」就是这个原因。现在客户端只发一个请求，服务端读方块实体、
 * 把配置写进玩家手里的物品。
 */
public final class FuzhouMachineCopy {

    public static final ResourceLocation CHANNEL_COPY = new ResourceLocation("mtrlte", "fuzhou_machine_copy");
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
            Net.registerServer(CHANNEL_COPY, (server, player, buf) -> {
                final BlockPos pos = buf.readBlockPos();
                server.execute(() -> copyToHeldItem(player, pos));
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] fuzhou machine copy channel unavailable", t);
        }
    }

    private static void copyToHeldItem(final ServerPlayer player, final BlockPos pos) {
        // 不写死方向：把「同一方块类型的六个相邻格」都试一遍 —— 竖着两格（售票机）和
        // 横着两格（MTR 那些左右分段的方块）都能认到带数据的那一半
        FuzhouMachineBlockEntity machine = null;
        for (final BlockPos candidate : neighbours(player.level(), pos)) {
            if (player.level().getBlockEntity(candidate) instanceof final FuzhouMachineBlockEntity found) {
                machine = found;
                break;
            }
        }
        if (machine == null) {
            copyXiamenMachine(player, pos);
            return;
        }
        // 和原版拾取方块一样：手里不是这台机器就先把手里换成它，再打 NBT
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof final BlockItem item) || item.getBlock() != FuzhouMachines.block()) {
            stack = new ItemStack(FuzhouMachines.block());
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        }
        final CompoundTag config = new CompoundTag();
        config.putInt("Mode", machine.mode());
        config.putInt("Source", machine.colorSource());
        config.putInt("Custom", machine.customColor());
        config.putInt("Line", machine.lineColor());
        config.putString("Text", machine.ledText());
        config.putBoolean("Scroll", machine.ledScroll());
        stack.getOrCreateTag().put(TAG_CONFIG, config);
        player.displayClientMessage(Component.translatable("message.mtrlte.mosaic.copied"), true);
    }

    /** 厦门 / 港铁那两台没有方块实体：模式在方块状态 {@code UI} 里。 */
    private static void copyXiamenMachine(final ServerPlayer player, final BlockPos pos) {
        for (final BlockPos candidate : neighbours(player.level(), pos)) {
            final BlockState state = player.level().getBlockState(candidate);
            if (!(state.getBlock() instanceof final dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock block)) {
                continue;
            }
            ItemStack stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof final BlockItem item) || item.getBlock() != block) {
                stack = new ItemStack(block);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }
            final CompoundTag config = new CompoundTag();
            config.putInt("Mode", block.uiOf(state).ordinal());
            stack.getOrCreateTag().put(TAG_CONFIG, config);
            player.displayClientMessage(Component.translatable("message.mtrlte.mosaic.copied"), true);
            return;
        }
    }

    /**
     * 点击位置 + 同一方块类型的六邻格。
     *
     * <p>不写死上下：售票机是竖着两格、MTR 的 PIDS / 屏蔽门是横着两格，靠「同类型」判断比靠方向稳。
     */
    private static List<BlockPos> neighbours(final BlockGetter level, final BlockPos pos) {
        final Block block = level.getBlockState(pos).getBlock();
        final List<BlockPos> out = new ArrayList<>();
        out.add(pos);
        for (final Direction direction : Direction.values()) {
            final BlockPos next = pos.relative(direction);
            if (level.getBlockState(next).getBlock() == block) {
                out.add(next);
            }
        }
        return out;
    }

    /** 客户端：ctrl+中键点在售票机上时发请求（由 Forge 的 InteractionKeyMappingTriggered 事件调）。 */
    public static boolean tryCopy(final Minecraft client) {
        if (client == null || client.player == null || client.level == null) {
            return false;
        }
        if (!net.minecraft.client.gui.screens.Screen.hasControlDown()) {
            return false;
        }
        final HitResult target = client.hitResult;
        if (!(target instanceof final BlockHitResult hit) || target.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        // 上下两格都要认：方块实体只在上半段，但玩家经常点下半段
        final BlockPos hitPos = hit.getBlockPos();
        BlockPos machinePos = null;
        for (final BlockPos candidate : neighbours(client.level, hitPos)) {
            final boolean isFuzhou = client.level.getBlockEntity(candidate) instanceof FuzhouMachineBlockEntity;
            final boolean isXiamen = client.level.getBlockState(candidate).getBlock()
                    instanceof dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
            if (isFuzhou || isXiamen) {
                machinePos = candidate;
                break;
            }
        }
        if (machinePos == null) {
            return false;
        }
        final FriendlyByteBuf buf = Net.buf();
        buf.writeBlockPos(machinePos);
        Net.sendToServer(CHANNEL_COPY, buf);
        return true;
    }
}
