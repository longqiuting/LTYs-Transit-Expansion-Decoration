// PSL 的网络层：S2C 打开面板（带隔离状态）、C2S 面板操作（隔离/复位、开门、关门）。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** PSL 面板协议。 */
public final class PslNet {

    public static final Identifier CHANNEL_OPEN = new Identifier("mtrlte", "psl_open");
    public static final Identifier CHANNEL_ACTION = new Identifier("mtrlte", "psl_action");

    /** 面板动作：切换隔离、开全部门、关全部门。 */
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
            LteLog.LOGGER.warn("[lte] psl channel unavailable", t);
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
                    PslDoors.setPlatformDoors(player.getWorld(), psl.platformId(), true);
                }
            }
            case ACTION_CLOSE -> {
                if (psl.isolated()) {
                    PslDoors.setPlatformDoors(player.getWorld(), psl.platformId(), false);
                }
            }
            default -> {
                // 未知动作：忽略
            }
        }
    }
}
