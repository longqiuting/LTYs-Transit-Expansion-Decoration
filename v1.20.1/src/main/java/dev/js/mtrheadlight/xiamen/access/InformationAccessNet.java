// 资料取阅栏的单块配置通道：刷子开界面（S2C）/ 保存文案（C2S）/ 配置变更（S2C）。
package dev.js.mtrheadlight.xiamen.access;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardSettings;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 「厦门地铁资料取阅栏」单块配置的通道 {@code mtrlte:information_access_cfg}：一个通道三个包袱，
 * 第一字节区分（做法照 {@code ClockNet} / {@code LiquidScannerNet} 的刷子界面通道）：
 *
 * <ul>
 *   <li>{@link #KIND_OPEN} <b>S2C</b> —— 刷子右键后，服务端把这一块自己保存的文案推给点它的玩家，
 *       客户端收到就开 {@link dev.js.mtrheadlight.decor.InformationAccessConfigScreen}（单块模式）；</li>
 *   <li>{@link #KIND_SAVE} <b>C2S</b> —— 界面点「保存」/ ESC，把整段文案写回来；</li>
 *   <li>{@link #KIND_SYNC} <b>S2C</b> —— 配置改完了：把新文案推给「看得见这一格」的客户端，
 *       客户端直接写进它自己那份方块实体（{@link InformationAccessBlockEntity#applyClientConfig}）。</li>
 * </ul>
 *
 * <h2>为什么开界面要服务端点头</h2>
 * <p>配置是服务端权威（要落盘、要防作弊），客户端不能自己编一份出来当「当前文案」；
 * 仪表板那份全局配置与单块文案的优先级走和售票机同一套三档覆盖
 * （{@link DashboardSettings#resolvedAccessContent(String, String, boolean)}，看本块 {@code configured} 标志）。
 *
 * <h2>写回时校验什么（按顺序）</h2>
 * <ol>
 *   <li>玩家 / 坐标不为空；</li>
 *   <li>区块已加载；</li>
 *   <li>离方块不超过 {@value #MAX_DISTANCE} 格（刷子够得着的距离，防远处改别人家的取阅栏）；</li>
 *   <li>那一格真的还是 {@link InformationAccessBlock}，方块实体真的是 {@link InformationAccessBlockEntity}；</li>
 *   <li>文案按 {@link DashboardSettings#MAX_ACCESS_TEXT} 截断（{@link DashboardSettings#clampAccessText}）。</li>
 * </ol>
 *
 * <p>没装 LTE 的客户端 {@code canSend} 为 false，刷子右键什么都不发生 —— 取阅栏本身照常取书。
 */
public final class InformationAccessNet {

    /** 通道 id。 */
    public static final Identifier ID = new Identifier("mtrlte", "information_access_cfg");

    /** S2C：开单块配置界面（pos + 本块文案）。 */
    public static final byte KIND_OPEN = 0;
    /** C2S：保存本块文案（pos + 文案）。 */
    public static final byte KIND_SAVE = 1;
    /** S2C：配置变更（pos + 文案 + configured）—— 客户端直接写进自己那份方块实体。 */
    public static final byte KIND_SYNC = 2;

    /** 玩家离方块多远之内还能改配置（格，平方比较）。 */
    private static final int MAX_DISTANCE = 64;

    private static boolean registered;

    private InformationAccessNet() {
    }

    /** 服务端接收器（两端都调一次，幂等；客户端只收 S2C 的接收器在 {@code InformationAccessClient}）。 */
    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        try {
            ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> {
                final byte kind;
                final BlockPos pos;
                final String text;
                try {
                    kind = buf.readByte();
                    pos = buf.readBlockPos();
                    text = kind == KIND_SAVE ? buf.readString(DashboardSettings.MAX_ACCESS_TEXT) : null;
                } catch (final Throwable bad) {
                    return; // 坏包：当没收到，绝不半截写配置。
                }
                if (kind != KIND_SAVE) {
                    return;
                }
                server.execute(() -> applySave(player, pos, text));
            });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] information access config channel unavailable", t);
        }
    }

    // ---------------------------------------------------------------- S2C

    /** 把这一块自己的文案推给玩家，让客户端开单块配置界面（服务端调）。 */
    public static void sendOpen(final ServerPlayerEntity player, final BlockPos pos,
                                final InformationAccessBlockEntity entity) {
        if (player == null || pos == null || !ServerPlayNetworking.canSend(player, ID)) {
            return;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_OPEN);
        buf.writeBlockPos(pos);
        buf.writeString(entity == null ? "" : entity.text(), DashboardSettings.MAX_ACCESS_TEXT);
        ServerPlayNetworking.send(player, ID, buf);
    }

    /**
     * 配置改完：把新文案推给看得见这一格的客户端（服务端调，{@link InformationAccessBlockEntity} 里调）。
     * {@code world} 必须是服务端世界；客户端调到就直接返回（否则会自己给自己发包）。
     */
    public static void sendConfig(final World world, final BlockPos pos,
                                  final String text, final boolean configured) {
        if (!(world instanceof final ServerWorld serverWorld) || pos == null) {
            return;
        }
        for (final ServerPlayerEntity player : PlayerLookup.tracking(serverWorld, pos)) {
            if (ServerPlayNetworking.canSend(player, ID)) {
                ServerPlayNetworking.send(player, ID, syncPacket(pos, text, configured));
            }
        }
    }

    private static PacketByteBuf syncPacket(final BlockPos pos, final String text, final boolean configured) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_SYNC);
        buf.writeBlockPos(pos);
        buf.writeString(text == null ? "" : text, DashboardSettings.MAX_ACCESS_TEXT);
        buf.writeBoolean(configured);
        return buf;
    }

    // ---------------------------------------------------------------- 写

    /** 打包 C2S「保存本块文案」（客户端调，本来就在主线程）。 */
    public static PacketByteBuf savePacket(final BlockPos pos, final String text) {
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(KIND_SAVE);
        buf.writeBlockPos(pos);
        buf.writeString(text == null ? "" : text, DashboardSettings.MAX_ACCESS_TEXT);
        return buf;
    }

    /** 服务端：校验 + 写进方块实体（{@code applyConfig} 再负责同步另一半与客户端）。 */
    private static void applySave(final ServerPlayerEntity player, final BlockPos pos, final String text) {
        final InformationAccessBlockEntity entity = resolve(player, pos);
        if (entity == null) {
            return;
        }
        entity.applyConfig(text);
    }

    /** 公共校验：距离 / 区块 / 方块 / 方块实体，任何一条不过都返回 {@code null}。 */
    private static InformationAccessBlockEntity resolve(final ServerPlayerEntity player, final BlockPos pos) {
        if (player == null || pos == null) {
            return null;
        }
        final World world = player.getWorld();
        if (world == null || !world.isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
            return null;
        }
        if (player.getBlockPos().getSquaredDistance(pos) > (double) MAX_DISTANCE * MAX_DISTANCE) {
            return null;
        }
        final BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof InformationAccessBlock)) {
            return null;
        }
        if (world.getBlockEntity(pos) instanceof final InformationAccessBlockEntity be) {
            return be;
        }
        // 理论上不该走到这里（方块自己创建方块实体）；真没有就补一个，
        // 免得「界面能开、保存了却什么都没发生」。
        final InformationAccessBlockEntity created = new InformationAccessBlockEntity(pos, state);
        world.addBlockEntity(created);
        return created;
    }
}
