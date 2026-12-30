// 紧急停车提示的网络层（mtrlte:esb_alert，S2C）：激活/恢复广播 + 进服补发。
// 这个类只被服务端（和公共代码）引用，不准出现任何 net.minecraft.client.* 。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 紧急停车提示的通道：{@code mtrlte:esb_alert}（S2C）。
 *
 * <ul>
 *   <li>{@link #KIND_SET}：某站台进入紧急停车，携带 platformId + 提示文本；</li>
 *   <li>{@link #KIND_CLEAR}：某站台恢复运行，携带 platformId；</li>
 *   <li>{@link #KIND_SYNC}：整份快照（进服补发 / 清掉客户端残留）。</li>
 * </ul>
 *
 * <p>服务端在内存里记一份 {@code platformId → 提示文本}（{@link #ALERTS}）：激活/恢复时更新，
 * 新玩家进服时整份发给他；服务端重启后这份内存表是空的，{@link #textOf} 会用存档里的
 * {@link XiamenEsbState.Engagement} 现算一份补上。
 */
public final class XiamenEsbNet {

    /** 通道 id。 */
    public static final Identifier CHANNEL = new Identifier("mtrlte", "esb_alert");

    /** S2C：站台进入紧急停车（long platformId + String text）。 */
    public static final byte KIND_SET = 0;
    /** S2C：站台恢复运行（long platformId）。 */
    public static final byte KIND_CLEAR = 1;
    /** S2C：整份快照（varInt count + (long platformId + String text)[]）。 */
    public static final byte KIND_SYNC = 2;

    /** 一条激活中的提示：所在维度 + 提示文本。 */
    private record Alert(RegistryKey<World> dimension, String text) {
    }

    /** 当前激活中的提示文本（platformId → 维度 + text）。只在服务端主线程写。 */
    private static final Map<Long, Alert> ALERTS = new LinkedHashMap<>();

    /** 每个在线玩家上次同步时的维度（换维度时重新 SYNC，清掉旧维度残留提示）。 */
    private static final Map<UUID, RegistryKey<World>> PLAYER_DIMENSION = new LinkedHashMap<>();

    private static boolean registered;

    static void reset() {
        ALERTS.clear();
        PLAYER_DIMENSION.clear();
    }

    private XiamenEsbNet() {
    }

    /** 服务端注册（进服补发）。由 {@code XiamenEsbObjects#register()} 调一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
                try {
                    PLAYER_DIMENSION.put(handler.player.getUuid(), handler.player.getWorld().getRegistryKey());
                    sendSync(handler.player, server);
                } catch (final Throwable ignored) {
                    // 补发失败不影响进服。
                }
            });
            ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                    PLAYER_DIMENSION.remove(handler.player.getUuid()));
            ServerTickEvents.END_SERVER_TICK.register(server -> {
                try {
                    for (final ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                        final RegistryKey<World> dimension = player.getWorld().getRegistryKey();
                        final RegistryKey<World> last = PLAYER_DIMENSION.put(player.getUuid(), dimension);
                        if (!dimension.equals(last)) {
                            // 玩家换了维度：重发新维度的快照（客户端 SYNC 会先清空旧提示）。
                            sendSync(player, server);
                        }
                    }
                } catch (final Throwable ignored) {
                    // 同步失败不影响 tick。
                }
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] could not hook the esb alert join sync", t);
        }
    }

    // ---------------------------------------------------------------- 服务端事件

    /** 某站台进入紧急停车：只发给与该维度同一维度的在线玩家。 */
    public static void engaged(final MinecraftServer server, final RegistryKey<World> dimension,
                               final long platformId, final String text) {
        final String value = text == null ? "" : text;
        ALERTS.put(Long.valueOf(platformId), new Alert(dimension, value));
        if (server == null) {
            return;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_SET);
        buf.writeLong(platformId);
        buf.writeString(value, 32767);
        broadcast(server, dimension, buf);
    }

    /** 某站台恢复运行：只清同维度在线玩家那里的对应提示。 */
    public static void cleared(final MinecraftServer server, final RegistryKey<World> dimension,
                               final long platformId) {
        ALERTS.remove(Long.valueOf(platformId));
        if (server == null) {
            return;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_CLEAR);
        buf.writeLong(platformId);
        broadcast(server, dimension, buf);
    }

    // ---------------------------------------------------------------- S2C

    private static void broadcast(final MinecraftServer server, final RegistryKey<World> dimension,
                                  final PacketByteBuf buf) {
        final ServerWorld world = server.getWorld(dimension);
        if (world == null) {
            return;
        }
        for (final ServerPlayerEntity player : PlayerLookup.world(world)) {
            if (!player.hasPermissionLevel(2)) {
                continue; // 只发给有 OP 权限的玩家
            }
            if (ServerPlayNetworking.canSend(player, CHANNEL)) {
                ServerPlayNetworking.send(player, CHANNEL, buf);
            }
        }
    }

    /** 把当前所有激活中的提示整份推给一个玩家（进服补发）。 */
    public static void sendSync(final ServerPlayerEntity player, final MinecraftServer server) {
        if (player == null || server == null || !ServerPlayNetworking.canSend(player, CHANNEL)) {
            return;
        }
        if (!player.hasPermissionLevel(2)) {
            // 非 OP 不该看到告警；发一份空快照，把客户端可能残留的提示清掉。
            final PacketByteBuf empty = PacketByteBufs.create();
            empty.writeByte(KIND_SYNC);
            empty.writeVarInt(0);
            ServerPlayNetworking.send(player, CHANNEL, empty);
            return;
        }
        // 存档里的激活项 + 走一遍内存表（重启后内存表为空，用重建逻辑现算）。
        // 只补发玩家所在维度的站台，其他维度的提示不发（他看不到那些站台）。
        final RegistryKey<World> playerDimension = player.getWorld().getRegistryKey();
        final List<XiamenEsbState.Engagement> all = new java.util.ArrayList<>(XiamenEsbState.get(server).all());
        final Map<Long, String> entries = new LinkedHashMap<>();
        for (final XiamenEsbState.Engagement engagement : all) {
            if (engagement.awaitingVerification || !playerDimension.equals(engagement.dimension)) continue;
            final Alert alert = ALERTS.get(Long.valueOf(engagement.platformId));
            String text = alert != null && alert.dimension().equals(engagement.dimension)
                    ? alert.text() : null;
            if (text == null) {
                text = XiamenEsbDispatch.rebuildAlertText(server, engagement);
                ALERTS.put(Long.valueOf(engagement.platformId), new Alert(engagement.dimension, text));
            }
            entries.put(Long.valueOf(engagement.platformId), text);
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_SYNC);
        buf.writeVarInt(entries.size());
        for (final Map.Entry<Long, String> entry : entries.entrySet()) {
            buf.writeLong(entry.getKey().longValue());
            buf.writeString(entry.getValue() == null ? "" : entry.getValue(), 32767);
        }
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }
}
