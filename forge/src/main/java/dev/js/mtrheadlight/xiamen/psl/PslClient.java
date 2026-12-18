// PSL 的客户端接线：cutout 渲染层、面板/门覆写接收器、第三方门覆写补推。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.ClientInit;
import dev.js.mtrheadlight.forge.platform.Layers;
import dev.js.mtrheadlight.forge.platform.Net;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

/**
 * PSL 客户端入口（Fabric 侧 {@code PslObjects#registerClient}）。
 *
 * <p>三件事：
 * <ol>
 *   <li><b>cutout 渲染层</b>：PSL 三张面板贴图 / 三张箭头贴图都有大片 alpha=0
 *       （{@code psl_arrow_*.png} 每张透明像素 12288 / 65536，{@code psl_control_panel*.png}
 *       各 1544192 / 4194304），落在 solid 层上透明处会画成黑块；</li>
 *   <li><b>接收器</b>：{@code psl_doors}（门覆写表）与 {@code psl_open}（面板参数）；</li>
 *   <li><b>每 10 tick 补推</b>：方速 / metropolis 的隔离字段在自己方块实体里，不会自动同步，
 *       客户端要按覆写表再压一次才看得到（Fabric 用 {@code ClientTickEvents.END_CLIENT_TICK}，
 *       这里用 {@link TickEvent.ClientTickEvent} 的 END 相位，等价）。</li>
 * </ol>
 */
public final class PslClient implements ClientInit {

    private static int clientReapply;

    /**
     * 静态入口，给双端代码（{@code PslObjects#registerClient}）留一行 {@code invokestatic}。
     *
     * <p>为什么必须是静态方法而不是让调用方 {@code new PslClient()}：{@code new} 在字节码里
     * 会带上 {@code PslClient} 的类型常量，专用服务端加载调用方类时可能被
     * {@code RuntimeDistCleaner} 提前解析。{@code invokestatic} 的目标类解析是惰性的，
     * 服务端永远走不到这里，也就永远不会加载本类。
     */
    public static void install() {
        new PslClient().onInitializeClient();
    }

    /** 与 java-gen {@code PslObjects#registerClient()} 的调用名保持一致。 */
    public static void registerClient() {
        install();
    }

    @Override
    public void onInitializeClient() {
        try {
            Layers.put(PslObjects.block(), RenderType.cutout());
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl cutout layer unavailable", t);
        }

        try {
            Net.registerClient(PslNet.CHANNEL_DOORS, PslClient::receiveDoors);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl door override channel unavailable", t);
        }

        try {
            Net.registerClient(PslNet.CHANNEL_OPEN, PslClient::receiveOpen);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl panel unavailable on the client", t);
        }

        try {
            MinecraftForge.EVENT_BUS.addListener(PslClient::onClientTick);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl client reapply unavailable", t);
        }
    }

    /** {@code psl_doors}：varint n，n × (BlockPos, boolean)；n = 0 = 撤销全部覆写。 */
    private static void receiveDoors(final Minecraft client, final net.minecraft.network.FriendlyByteBuf buf) {
        final int count = buf.readVarInt();
        final List<BlockPos> positions = new ArrayList<>();
        final List<Boolean> states = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            positions.add(buf.readBlockPos());
            states.add(buf.readBoolean());
        }
        client.execute(() -> {
            final ClientLevel world = Minecraft.getInstance().level;
            if (world == null) {
                return;
            }
            // 只清覆写、不清动画：清动画会让关门从「关」的位置重新起步 → 没有动画
            PslDoorOverride.clearOverrides(world);
            for (int i = 0; i < positions.size(); i++) {
                PslDoorOverride.put(world, positions.get(i), states.get(i));
                // 方速的门状态在自己 BE 里，客户端也要推一次才看得到
                PslAdapters.apply(world, positions.get(i), states.get(i));
            }
        });
    }

    /** {@code psl_open}：面板参数 + 本站台列表。 */
    private static void receiveOpen(final Minecraft client, final net.minecraft.network.FriendlyByteBuf buf) {
        final BlockPos pos = buf.readBlockPos();
        final boolean isolated = buf.readBoolean();
        final long platformId = buf.readLong();
        final boolean desiredOpen = buf.readBoolean();
        final int count = buf.readVarInt();
        final long[] ids = new long[count];
        final String[] names = new String[count];
        for (int i = 0; i < count; i++) {
            ids[i] = buf.readLong();
            names[i] = buf.readUtf(96);
        }
        client.execute(() -> Minecraft.getInstance().setScreen(
                new PslScreen(pos, isolated, platformId, desiredOpen, ids, names)));
    }

    private static void onClientTick(final TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        final ClientLevel world = Minecraft.getInstance().level;
        if (world == null || ++clientReapply % 10 != 0) {
            return;
        }
        PslDoorOverride.entries(world).forEach((key, open) -> {
            final BlockPos pos = BlockPos.of(key);
            PslAdapters.apply(world, pos, open);
            PslAdapters.applyMetropolis(world, pos, open);
        });
    }
}
