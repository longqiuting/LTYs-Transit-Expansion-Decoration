// PSL 的网络层：S2C 打开面板（隔离状态 + 站台列表）、S2C 门覆写、C2S 面板动作。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * PSL 面板协议。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslNet.java} 一一对应）：
 * {@code PacketByteBufs.create()} → {@link Net#buf}，
 * {@code ServerPlayNetworking.registerGlobalReceiver / send} → {@link Net#registerServer} / {@link Net#send}，
 * {@code ServerPlayerEntity} → {@link ServerPlayer}，{@code getWorld()} → {@code level()}，
 * {@code sendMessage(Text, true)} → {@code displayClientMessage(Component, true)}。
 *
 * <p><b>包体字节与 Fabric 侧完全一致</b>（kind 由频道决定，字段顺序不变）：
 * <ul>
 *   <li>{@code psl_open} S2C：BlockPos, boolean isolated, long platformId, boolean desiredOpen,
 *       varint n, n × (long id, utf(96) name)；</li>
 *   <li>{@code psl_action} C2S：BlockPos, varint action(0 隔离/1 开/2 关)；</li>
 *   <li>{@code psl_set_platform} C2S：BlockPos, long id；</li>
 *   <li>{@code psl_doors} S2C：varint n，n × (BlockPos, boolean)；n = 0 表示撤销全部覆写。</li>
 * </ul>
 */
public final class PslNet {

    public static final ResourceLocation CHANNEL_OPEN = new ResourceLocation("mtrlte", "psl_open");
    public static final ResourceLocation CHANNEL_ACTION = new ResourceLocation("mtrlte", "psl_action");
    public static final ResourceLocation CHANNEL_SET_PLATFORM = new ResourceLocation("mtrlte", "psl_set_platform");
    /** S2C：这批门进入/退出隔离覆写（空列表 = 撤销）。 */
    public static final ResourceLocation CHANNEL_DOORS = new ResourceLocation("mtrlte", "psl_doors");

    public static final int ACTION_TOGGLE_ISOLATE = 0;
    public static final int ACTION_OPEN = 1;
    public static final int ACTION_CLOSE = 2;

    private static boolean registered;

    private PslNet() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            Net.registerServer(CHANNEL_ACTION, (server, player, buf) -> {
                final BlockPos pos = buf.readBlockPos();
                final int action = buf.readVarInt();
                server.execute(() -> apply(player, pos, action));
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl action channel unavailable", t);
        }
        try {
            Net.registerServer(CHANNEL_SET_PLATFORM, (server, player, buf) -> {
                final BlockPos pos = buf.readBlockPos();
                final long platformId = buf.readLong();
                server.execute(() -> {
                    if (player.level().getBlockEntity(pos) instanceof final PslBlockEntity psl) {
                        psl.setPlatformId(platformId);
                        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                "message.mtrlte.psl.platform_set"), true);
                    }
                });
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl platform channel unavailable", t);
        }
        // 两个纯 S2C 频道也要在服务端登记一次：Forge 的 SimpleChannel 只有注册过 message
        // 才允许 send，否则面板/门覆写包在专用服务器上会抛「message not registered」。
        try {
            Net.registerServer(CHANNEL_OPEN, (server, player, buf) -> {
            });
            Net.registerServer(CHANNEL_DOORS, (server, player, buf) -> {
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl panel channel unavailable", t);
        }
    }

    public static void open(final ServerPlayer player, final BlockPos pos) {
        try {
            final BlockEntity entity = player.level().getBlockEntity(pos);
            if (!(entity instanceof final PslBlockEntity psl)) {
                return;
            }
            final FriendlyByteBuf buf = Net.buf();
            buf.writeBlockPos(pos);
            buf.writeBoolean(psl.isolated());
            buf.writeLong(psl.platformId());
            buf.writeBoolean(psl.desiredOpen());

            // 站台列表：面板里「选择站台」用（自动识别不到时能手工绑）
            final List<Platform> platforms = new ArrayList<>();
            try {
                final RailwayData data = RailwayData.getInstance(player.level());
                if (data != null) {
                    for (final Platform p0 : data.platforms) {
                        // 只列本站：PSL 附近 64 格内的站台
                        if (p0.getMidPos().distSqr(pos) <= 64.0 * 64.0) {
                            platforms.add(p0);
                        }
                    }
                }
            } catch (final Throwable ignored) {
                // 拿不到就发空列表
            }
            platforms.sort(Comparator.comparing(p -> p.name == null ? "" : p.name));
            buf.writeVarInt(platforms.size());
            for (final Platform platform : platforms) {
                buf.writeLong(platform.id);
                buf.writeUtf(platform.name == null ? "" : platform.name, 96);
            }
            Net.send(player, CHANNEL_OPEN, buf);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl panel could not open at {}", pos, t);
        }
    }

    /** 把一批门的覆写状态发给客户端（渲染要用）。{@code open == null} = 撤销。 */
    public static void sendDoors(final ServerLevel world, final List<BlockPos> doors, final Boolean open) {
        if (doors == null || doors.isEmpty()) {
            return;
        }
        // 先编成一份字节再逐人发：Net.send 会把 buf 读空，同一个 buf 发第二个人就是空的。
        final FriendlyByteBuf tmp = Net.buf();
        if (open == null) {
            tmp.writeVarInt(0);
        } else {
            tmp.writeVarInt(doors.size());
            for (final BlockPos pos : doors) {
                tmp.writeBlockPos(pos);
                tmp.writeBoolean(open);
            }
        }
        final byte[] payload = new byte[tmp.readableBytes()];
        tmp.readBytes(payload);
        for (final ServerPlayer player : world.players()) {
            final FriendlyByteBuf out = Net.buf();
            out.writeBytes(payload);
            Net.send(player, CHANNEL_DOORS, out);
        }
    }

    /** 同一站台的其它 PSL 一起改成同样的状态（谁操作都一致）。 */
    private static void mirror(final ServerPlayer player, final BlockPos pos, final PslBlockEntity psl) {
        for (final BlockPos peer : PslRegistry.peers(player.level(), psl.platformId(), pos)) {
            if (player.level().getBlockEntity(peer) instanceof final PslBlockEntity other) {
                other.setIsolate(psl.isolated());
                other.setDesiredOpen(psl.desiredOpen());
            }
        }
    }

    private static void apply(final ServerPlayer player, final BlockPos pos, final int action) {
        final BlockEntity entity = player.level().getBlockEntity(pos);
        if (!(entity instanceof final PslBlockEntity psl)) {
            return;
        }
        switch (action) {
            case ACTION_TOGGLE_ISOLATE -> {
                final boolean isolated = !psl.isolated();
                psl.setIsolate(isolated);
                if (isolated) {
                    PslDoors.applyIsolation(player.level(), psl.platformId(), psl.desiredOpen(), true);
                } else {
                    PslDoors.clearIsolation(player.level(), psl.platformId());
                }
                mirror(player, pos, psl);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        psl.isolated() ? "message.mtrlte.psl.isolated" : "message.mtrlte.psl.reset"), true);
            }
            case ACTION_OPEN -> {
                if (psl.isolated()) {
                    psl.setDesiredOpen(true);
                    PslDoors.applyIsolation(player.level(), psl.platformId(), true, true);
                    mirror(player, pos, psl);
                }
            }
            case ACTION_CLOSE -> {
                if (psl.isolated()) {
                    psl.setDesiredOpen(false);
                    PslDoors.applyIsolation(player.level(), psl.platformId(), false, true);
                    mirror(player, pos, psl);
                }
            }
            default -> {
                // 未知动作：忽略
            }
        }
    }
}
