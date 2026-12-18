// PSL 的网络层：S2C 打开面板（隔离状态 + 站台列表）、C2S 面板动作。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** PSL 面板协议。 */
public final class PslNet {

    public static final Identifier CHANNEL_OPEN = new Identifier("mtrlte", "psl_open");
    public static final Identifier CHANNEL_ACTION = new Identifier("mtrlte", "psl_action");
    public static final Identifier CHANNEL_SET_PLATFORM = new Identifier("mtrlte", "psl_set_platform");
    /** S2C：这批门进入/退出隔离覆写（null = 撤销）。 */
    public static final Identifier CHANNEL_DOORS = new Identifier("mtrlte", "psl_doors");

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
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_ACTION,
                    (server, player, handler, buf, responseSender) -> {
                        final BlockPos pos = buf.readBlockPos();
                        final int action = buf.readVarInt();
                        server.execute(() -> apply(player, pos, action));
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl action channel unavailable", t);
        }
        try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_SET_PLATFORM,
                    (server, player, handler, buf, responseSender) -> {
                        final BlockPos pos = buf.readBlockPos();
                        final long platformId = buf.readLong();
                        server.execute(() -> {
                            if (player.getWorld().getBlockEntity(pos) instanceof final PslBlockEntity psl) {
                                psl.setPlatformId(platformId);
                                player.sendMessage(Text.translatable(
                                        "message.mtrlte.psl.platform_set"), true);
                            }
                        });
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl platform channel unavailable", t);
        }
    }

    public static void open(final ServerPlayerEntity player, final BlockPos pos) {
        try {
            final BlockEntity entity = player.getWorld().getBlockEntity(pos);
            if (!(entity instanceof final PslBlockEntity psl)) {
                return;
            }
            final PacketByteBuf buf = PacketByteBufs.create();
            buf.writeBlockPos(pos);
            buf.writeBoolean(psl.isolated());
            buf.writeLong(psl.platformId());
            buf.writeBoolean(psl.desiredOpen());

            // 站台列表：面板里「选择站台」用（自动识别不到时能手工绑）
            final List<Platform> platforms = new ArrayList<>();
            try {
                final RailwayData data = RailwayData.getInstance(player.getWorld());
                if (data != null) {
                    for (final Platform p0 : data.platforms) {
                        // 只列本站：PSL 附近 64 格内的站台
                        if (p0.getMidPos().isWithinDistance(pos, 64.0)) {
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
                buf.writeString(platform.name == null ? "" : platform.name, 96);
            }
            ServerPlayNetworking.send(player, CHANNEL_OPEN, buf);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl panel could not open at {}", pos, t);
        }
    }

    /** 把一批门的覆写状态发给客户端（渲染要用）。 */
    public static void sendDoors(final net.minecraft.server.world.ServerWorld world,
                                 final java.util.List<BlockPos> doors, final Boolean open) {
        if (doors.isEmpty()) {
            return;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        if (open == null) {
            buf.writeVarInt(0);
        } else {
            buf.writeVarInt(doors.size());
            for (final BlockPos pos : doors) {
                buf.writeBlockPos(pos);
                buf.writeBoolean(open);
            }
        }
        for (final ServerPlayerEntity player : world.getPlayers()) {
            if (player.getWorld() == world) {
                ServerPlayNetworking.send(player, CHANNEL_DOORS, buf);
            }
        }
    }

    /** 同一站台的其它 PSL 一起改成同样的状态（谁操作都一致）。 */
    private static void mirror(final ServerPlayerEntity player, final BlockPos pos,
                               final PslBlockEntity psl) {
        for (final BlockPos peer : PslRegistry.peers(player.getWorld(), psl.platformId(), pos)) {
            if (player.getWorld().getBlockEntity(peer) instanceof final PslBlockEntity other) {
                other.setIsolate(psl.isolated());
                other.setDesiredOpen(psl.desiredOpen());
            }
        }
    }

    private static void apply(final ServerPlayerEntity player, final BlockPos pos, final int action) {
        // 权限：PSC/PSL 可操作玩家名单（默认允许，显式拒绝才拦）。
        final net.minecraft.server.MinecraftServer server = player.getServer();
        if (server != null && !dev.js.mtrheadlight.dashboard.DashboardRules.canPsl(server, player)) {
            player.sendMessage(Text.translatable("message.mtrlte.psl.denied"), false);
            return;
        }
        final BlockEntity entity = player.getWorld().getBlockEntity(pos);
        if (!(entity instanceof final PslBlockEntity psl)) {
            return;
        }
        switch (action) {
            case ACTION_TOGGLE_ISOLATE -> {
                final boolean isolated = !psl.isolated();
                psl.setIsolate(isolated);
                if (isolated) {
                    PslDoors.applyIsolation(player.getWorld(), psl.platformId(),
                            psl.desiredOpen(), true);
                } else {
                    PslDoors.clearIsolation(player.getWorld(), psl.platformId());
                }
                mirror(player, pos, psl);
                player.sendMessage(Text.translatable(psl.isolated()
                        ? "message.mtrlte.psl.isolated" : "message.mtrlte.psl.reset"), true);
            }
            case ACTION_OPEN -> {
                if (psl.isolated()) {
                    psl.setDesiredOpen(true);
                    PslDoors.applyIsolation(player.getWorld(), psl.platformId(), true, true);
                    mirror(player, pos, psl);
                }
            }
            case ACTION_CLOSE -> {
                if (psl.isolated()) {
                    psl.setDesiredOpen(false);
                    PslDoors.applyIsolation(player.getWorld(), psl.platformId(), false, true);
                    mirror(player, pos, psl);
                }
            }
            default -> {
                // 未知动作：忽略
            }
        }
    }
}
