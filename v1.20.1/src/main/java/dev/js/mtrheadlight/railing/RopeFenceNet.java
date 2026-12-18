// 隔离栏绳索配置通道：开面板（S2C）/ 快照（S2C）/ 保存（C2S），按玩家 UUID 存服务端 PersistentState。
package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/**
 * 绳索自定义配置的通道 {@code mtrlte:rope_fence_config}，第一字节区分：
 *
 * <ul>
 *   <li>{@link #KIND_OPEN} <b>S2C</b> —— 潜行右键隔离栏节点：带当前配置打开 {@code RopeFenceConfigScreen}；</li>
 *   <li>{@link #KIND_SNAPSHOT} <b>S2C</b> —— 进服 / 保存成功后把该玩家的配置推给客户端
 *       （写进 {@link RopeConfigClient}，渲染器读它）；</li>
 *   <li>{@link #KIND_SAVE} <b>C2S</b> —— 面板点「完成」：clamp（含资源包图标 id / 网络图床 URL
 *       的合法性与长度）→ 存进 {@link RopeConfigState} → 回快照。</li>
 * </ul>
 *
 * <p>本类<b>不引用任何 {@code net.minecraft.client.*}</b>；客户端接收器注册在 {@code RopeFenceClient}。
 */
public final class RopeFenceNet {

    /** 通道 id。 */
    public static final Identifier ID = new Identifier("mtrlte", "rope_fence_config");

    /** S2C：打开面板（带一份配置）。 */
    public static final byte KIND_OPEN = 0;
    /** S2C：配置快照（渲染用）。 */
    public static final byte KIND_SNAPSHOT = 1;
    /** C2S：保存（带一整份配置）。 */
    public static final byte KIND_SAVE = 2;

    private static boolean registered;

    private RopeFenceNet() {
    }

    /** 服务端接收器 + 进服快照（幂等）。由 {@code RopeFenceBlocks.register()} 调一次。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        try {
            ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> {
                final byte kind;
                final RopeConfig cfg;
                try {
                    kind = buf.readByte();
                    cfg = kind == KIND_SAVE ? RopeConfig.readBuf(buf) : null;
                } catch (final Throwable bad) {
                    return; // 坏包：当没收到。
                }
                server.execute(() -> {
                    if (kind == KIND_SAVE && cfg != null) {
                        applySave(server, player, cfg);
                    }
                });
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence config channel unavailable", t);
        }

        try {
            ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
                try {
                    sendSnapshot(handler.player, server);
                } catch (final Throwable ignored) {
                    // 发不出去只影响进服首帧，等下次保存/重连会再同步。
                }
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] could not hook the rope fence config join sync", t);
        }
    }

    /** 潜行右键节点：服务端把该玩家当前配置推下去打开面板。 */
    public static void open(final ServerPlayerEntity player) {
        if (player == null) {
            return;
        }
        try {
            final MinecraftServer server = player.getServer();
            final RopeConfig cfg = RopeConfigState.get(server).get(player.getUuid());
            send(player, KIND_OPEN, cfg);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence config panel could not open for {}", player.getEntityName(), t);
        }
    }

    /** 把某玩家的配置快照推给他。 */
    public static void sendSnapshot(final ServerPlayerEntity player, final MinecraftServer server) {
        if (player == null) {
            return;
        }
        send(player, KIND_SNAPSHOT, RopeConfigState.get(server).get(player.getUuid()));
    }

    private static void send(final ServerPlayerEntity player, final byte kind, final RopeConfig cfg) {
        if (player == null || !ServerPlayNetworking.canSend(player, ID)) {
            return;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(kind);
        (cfg == null ? new RopeConfig() : cfg).writeBuf(buf);
        ServerPlayNetworking.send(player, ID, buf);
    }

    /** 打包 C2S「保存」（客户端调）。 */
    public static PacketByteBuf savePacket(final RopeConfig cfg) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_SAVE);
        (cfg == null ? new RopeConfig() : cfg).writeBuf(buf);
        return buf;
    }

    private static void applySave(final MinecraftServer server, final ServerPlayerEntity player,
                                  final RopeConfig cfg) {
        if (server == null || player == null || cfg == null) {
            return;
        }
        final RopeConfig copy = cfg.copy();
        copy.clamp(); // 长度 / 数值 / 仅 http(s) 的 URL 校验都在 clamp 里
        // 双保险：服务端永不存非 http(s) 的图床链接。
        if (!copy.iconUrl.isEmpty() && !RopeConfig.isHttpUrl(copy.iconUrl)) {
            copy.iconUrl = "";
        }
        RopeConfigState.get(server).set(player.getUuid(), copy);
        send(player, KIND_SNAPSHOT, copy);
    }
}
