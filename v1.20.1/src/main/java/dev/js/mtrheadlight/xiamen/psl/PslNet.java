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

    private static void apply(final ServerPlayerEntity player, final BlockPos pos, final int action) {
        final BlockEntity entity = player.getWorld().getBlockEntity(pos);
        if (!(entity instanceof final PslBlockEntity psl)) {
            return;
        }
        switch (action) {
            case ACTION_TOGGLE_ISOLATE -> {
                psl.setIsolate(!psl.isolated());
                PslDoors.setPlatformDoors(player.getWorld(), psl.platformId(), !psl.isolated());
                player.sendMessage(Text.translatable(psl.isolated()
                        ? "message.mtrlte.psl.isolated" : "message.mtrlte.psl.reset"), true);
            }
            case ACTION_OPEN -> {
                if (psl.isolated()) {
                    psl.setDesiredOpen(true);
                    PslDoors.setPlatformDoors(player.getWorld(), psl.platformId(), true);
                }
            }
            case ACTION_CLOSE -> {
                if (psl.isolated()) {
                    psl.setDesiredOpen(false);
                    PslDoors.setPlatformDoors(player.getWorld(), psl.platformId(), false);
                }
            }
            default -> {
                // 未知动作：忽略
            }
        }
    }
}
