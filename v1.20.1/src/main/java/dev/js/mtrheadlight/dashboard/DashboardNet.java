// 仪表板全局配置通道 mtrlte:dashboard_cfg：S2C 快照 / C2S 保存。
package dev.js.mtrheadlight.dashboard;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** 权限名单 + 设备全局项的通道（照 {@code PidsAdSetNet} 的做法）。 */
public final class DashboardNet {

    public static final Identifier ID = new Identifier("mtrlte", "dashboard_cfg");

    /** S2C：整份快照。 */
    public static final byte KIND_SNAPSHOT = 0;
    /** C2S：整份保存。 */
    public static final byte KIND_SAVE = 1;

    /**
     * 整份保存包（C2S 自定义载荷）的硬上限：原版 1.20.1
     * {@code CustomPayloadC2SPacket.MAX_PAYLOAD_SIZE = 32767} 字节，超了构造包时直接抛异常。
     * 客户端发包前按编码后的整包长度检查，超限就拒绝保存并保留旧配置（不发、不覆盖本地镜像），
     * 不让自己静默丢改动。
     */
    public static final int MAX_SAVE_PACKET_BYTES = 32767;

    private static boolean registered;

    private DashboardNet() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        try {
            ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> {
                final DashboardSettings incoming;
                try {
                    if (buf.readByte() != KIND_SAVE) {
                        return;
                    }
                    incoming = DashboardSettings.readBuf(buf);
                } catch (final Throwable bad) {
                    return;
                }
                server.execute(() -> applySave(server, player, incoming));
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] dashboard channel unavailable", t);
        }

        try {
            ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
                try {
                    final ServerPlayerEntity player = handler.player;
                    final DashboardState state = DashboardState.get(server);
                    final boolean ownerChanged = state.ensureOwner(server, player);
                    final boolean changed = state.registerKnown(player.getUuid(), player.getEntityName());
                    if (changed || ownerChanged) {
                        broadcast(server, state);
                    } else {
                        send(player, server);
                    }
                } catch (final Throwable ignored) {
                    // 登记 / 快照失败不影响进服。
                }
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] could not hook the dashboard join sync", t);
        }
    }

    // ---------------------------------------------------------------- S2C

    public static PacketByteBuf snapshotPacket(final DashboardSettings settings) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_SNAPSHOT);
        (settings == null ? new DashboardSettings() : settings).writeBuf(buf);
        return buf;
    }

    public static void send(final ServerPlayerEntity player, final MinecraftServer server) {
        if (player == null || !ServerPlayNetworking.canSend(player, ID)) {
            return;
        }
        ServerPlayNetworking.send(player, ID, snapshotPacket(DashboardState.get(server).get()));
    }

    public static void broadcast(final MinecraftServer server, final DashboardState state) {
        if (server == null || state == null) {
            return;
        }
        final PacketByteBuf buf = snapshotPacket(state.get());
        for (final ServerPlayerEntity player : PlayerLookup.all(server)) {
            if (ServerPlayNetworking.canSend(player, ID)) {
                ServerPlayNetworking.send(player, ID, buf);
            }
        }
    }

    // ---------------------------------------------------------------- 写

    public static PacketByteBuf savePacket(final DashboardSettings settings) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_SAVE);
        (settings == null ? new DashboardSettings() : settings).writeBuf(buf);
        return buf;
    }

    private static void applySave(final MinecraftServer server, final ServerPlayerEntity player,
                                  final DashboardSettings incoming) {
        if (server == null || player == null || incoming == null) {
            return;
        }
        final DashboardState state = DashboardState.get(server);
        state.ensureOwner(server, player);
        if (!DashboardRules.canEdit(server, player)) {
            player.sendMessage(Text.translatable("message.mtrlte.dashboard.denied"), false);
            send(player, server);
            LteLog.LOGGER.info("[lte] dashboard save refused for {}", player.getEntityName());
            return;
        }
        // An item from an uninstalled mod must not prevent unrelated dashboard edits.
        if (!incoming.airportRules().equals(state.get().airportRules()) && !incoming.airportRules().validItems()) {
            player.sendMessage(Text.translatable("message.mtrlte.airport.invalid"), true);
            send(player, server);
            return;
        }
        if (state.get().owner() == null) {
            state.claimOwner(player.getUuid());
        }
        state.set(incoming);
        broadcast(server, state);
    }
}
