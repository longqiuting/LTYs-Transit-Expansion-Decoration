package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;

/**
 * PSL 的客户端专用代码（面板包 + 第三方门隔离字段重压）。
 *
 * <p>单独成类的原因：{@code PslObjects} 在<b>服务端入口</b>里被调用，一旦它自己的字节码
 * 引用了 {@code net.minecraft.client.world.ClientWorld}，专用服务端在校验类时就会
 * {@code NoClassDefFoundError: net/minecraft/class_638}。把这些方法搬出来后，
 * 服务端永远不会加载到客户端类。</p>
 */
public final class PslClient {
    private static boolean clientRegistered;
    private static int clientReapply;

    private PslClient() {
    }

    public static void registerClient() {
        // 第三方门（方速 / metropolis）的隔离字段不会自动同步，客户端每 10 tick 再压一次
        try {
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (client.world == null || ++clientReapply % 10 != 0) {
                    return;
                }
                PslDoorOverride.entries(client.world).forEach((key, open) -> {
                    final net.minecraft.util.math.BlockPos pos = net.minecraft.util.math.BlockPos.fromLong(key);
                    PslAdapters.apply(client.world, pos, open);
                    PslAdapters.applyMetropolis(client.world, pos, open);
                });
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl client reapply unavailable", t);
        }

        try {
            ClientPlayNetworking.registerGlobalReceiver(PslNet.CHANNEL_DOORS,
                    (client, handler, buf, sender) -> {
                        final int count = buf.readVarInt();
                        final java.util.List<net.minecraft.util.math.BlockPos> positions = new java.util.ArrayList<>();
                        final java.util.List<Boolean> states = new java.util.ArrayList<>();
                        for (int i = 0; i < count; i++) {
                            positions.add(buf.readBlockPos());
                            states.add(buf.readBoolean());
                        }
                        client.execute(() -> {
                            final net.minecraft.client.world.ClientWorld world =
                                    net.minecraft.client.MinecraftClient.getInstance().world;
                            if (world == null) {
                                return;
                            }
                            PslDoorOverride.clearOverrides(world);
                            for (int i = 0; i < positions.size(); i++) {
                                PslDoorOverride.put(world, positions.get(i), states.get(i));
                                // 方速的门状态在自己 BE 里，客户端也要推一次才看得到
                                PslAdapters.apply(world, positions.get(i), states.get(i));
                            }
                        });
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl door override channel unavailable", t);
        }

        if (clientRegistered) {
            return;
        }
        clientRegistered = true;
        try {
            ClientPlayNetworking.registerGlobalReceiver(PslNet.CHANNEL_OPEN,
                    (client, handler, buf, responseSender) -> {
                        final var pos = buf.readBlockPos();
                        final boolean isolated = buf.readBoolean();
                        final long platformId = buf.readLong();
                        final boolean desiredOpen = buf.readBoolean();
                        final int count = buf.readVarInt();
                        final long[] ids = new long[count];
                        final String[] names = new String[count];
                        for (int i = 0; i < count; i++) {
                            ids[i] = buf.readLong();
                            names[i] = buf.readString(96);
                        }
                        client.execute(() -> MinecraftClient.getInstance().setScreen(
                                new PslScreen(pos, isolated, platformId, desiredOpen, ids, names)));
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl panel unavailable on the client", t);
        }
    }
}
