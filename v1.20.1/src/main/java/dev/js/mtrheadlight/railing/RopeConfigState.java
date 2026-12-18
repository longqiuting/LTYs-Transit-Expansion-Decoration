// 每个玩家一份绳索自定义配置的服务端存档（world/data/mtrlte_rope_fence_configs.dat）。
package dev.js.mtrheadlight.railing;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

/**
 * 隔离栏绳索配置的权威存档：{@code UUID → RopeConfig}，存在主世界那一份
 * {@link PersistentState} 里（{@code data/mtrlte_rope_fence_configs.dat}），
 * 和 {@code ClockGlobalState} 一样的取法（任意维度都转主世界）。
 *
 * <p>配置是<b>每玩家一份</b>：不挂在某个节点 / 方块实体上，改一次所有绳索都跟着变；
 * 客户端渲染时读的是本地玩家那一份镜像（{@link RopeConfigClient}）。
 * 每份配置（颜色 / 资源包图标 id / 网络图床 URL / 宽高 / 间距 / 下垂）由
 * {@link RopeConfig#writeNbt} / {@link RopeConfig#readNbt} 整份序列化进本存档，
 * 所以新增的 {@code IconUrl} 字段自动随存档持久化。
 */
public final class RopeConfigState extends PersistentState {

    /** 存档 id / 文件名：{@code data/mtrlte_rope_fence_configs.dat}。 */
    public static final String ID = "mtrlte_rope_fence_configs";

    private final Map<UUID, RopeConfig> perPlayer = new ConcurrentHashMap<>();

    public RopeConfigState() {
    }

    public RopeConfigState(final NbtCompound nbt) {
        if (nbt == null) {
            return;
        }
        for (final String key : nbt.getKeys()) {
            try {
                final UUID id = UUID.fromString(key);
                this.perPlayer.put(id, RopeConfig.readNbt(nbt.getCompound(key)));
            } catch (final Throwable ignored) {
                // 坏 key 跳过，别让整份存档读不出来。
            }
        }
    }

    public static RopeConfigState get(final MinecraftServer server) {
        if (server == null) {
            return new RopeConfigState();
        }
        final ServerWorld overworld = server.getOverworld();
        if (overworld == null) {
            return new RopeConfigState();
        }
        return overworld.getPersistentStateManager()
                .getOrCreate(RopeConfigState::new, RopeConfigState::new, ID);
    }

    /** 某玩家的配置副本；没有就是默认（纯黑 / 无图标 / 间距 0.5 / 无下垂）。 */
    public RopeConfig get(final UUID player) {
        if (player == null) {
            return new RopeConfig();
        }
        final RopeConfig cfg = this.perPlayer.get(player);
        return cfg == null ? new RopeConfig() : cfg.copy();
    }

    /** 整份覆盖某玩家的配置并落盘。 */
    public void set(final UUID player, final RopeConfig cfg) {
        if (player == null || cfg == null) {
            return;
        }
        final RopeConfig copy = cfg.copy();
        copy.clamp();
        this.perPlayer.put(player, copy);
        this.markDirty();
        // 注意：这里只改「该玩家以后新建连接的默认配置」；已连好的绳索各自持有建连时的参数快照，
        // 不跟着这里联动（包括下垂 sag）。
    }

    /** 所有玩家配置里最大的下垂参数（服务端碰撞用的保守包络；没有配置就是 0）。 */
    public double maxSag() {
        double best = 0.0D;
        for (final RopeConfig cfg : this.perPlayer.values()) {
            if (cfg != null && Double.isFinite(cfg.sag) && cfg.sag > best) {
                best = cfg.sag;
            }
        }
        return best;
    }

    @Override
    public NbtCompound writeNbt(final NbtCompound nbt) {
        for (final Map.Entry<UUID, RopeConfig> entry : this.perPlayer.entrySet()) {
            final NbtCompound child = new NbtCompound();
            entry.getValue().writeNbt(child);
            nbt.put(entry.getKey().toString(), child);
        }
        return nbt;
    }
}
