// 隔离态的屏蔽门覆写：PSL 隔离时门由面板决定，列车怎么开都不影响（参考方速的 doorProgress 覆写思路）。
package dev.js.mtrheadlight.xiamen.psl;

import net.minecraft.util.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 门位置 → 是否强制打开（两端各存一份：服务端管碰撞/逻辑，客户端管渲染）。 */
public final class PslDoorOverride {

    private static final Map<RegistryKey<World>, Map<Long, Boolean>> OVERRIDES = new ConcurrentHashMap<>();

    /** 我们自己下发时置位，用来和外部（列车）调用区分开。 */
    private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** 动画状态：[起始 tick, 起点进度, 目标进度]。 */
    private static final Map<Long, float[]> ANIM = new HashMap<>();

    /** 全行程（tick）：14 tick ≈ 0.7 s；MTR 红石门是每 tick 2/32（0.5 s），这里稍慢一点。 */
    private static final float MOVE_TICKS = 14.0F;

    private PslDoorOverride() {
    }

    private static Map<Long, Boolean> map(final RegistryKey<World> key) {
        return OVERRIDES.computeIfAbsent(key, k -> new ConcurrentHashMap<>());
    }

    public static void put(final World world, final BlockPos pos, final boolean open) {
        if (world == null) {
            return;
        }
        map(world.getRegistryKey()).put(pos.asLong(), open);
    }

    public static void remove(final World world, final BlockPos pos) {
        if (world == null) {
            return;
        }
        final Map<Long, Boolean> m = OVERRIDES.get(world.getRegistryKey());
        if (m != null) {
            m.remove(pos.asLong());
        }
        ANIM.remove(pos.asLong());
    }

    public static Boolean get(final World world, final BlockPos pos) {
        if (world == null) {
            return null;
        }
        final Map<Long, Boolean> m = OVERRIDES.get(world.getRegistryKey());
        return m == null ? null : m.get(pos.asLong());
    }

    /** 只清覆写，不动动画状态（收包时用，否则关门会从「关」的位置重新起步 → 没有动画）。 */
    public static void clearOverrides(final World world) {
        if (world != null) {
            final Map<Long, Boolean> m = OVERRIDES.get(world.getRegistryKey());
            if (m != null) {
                m.clear();
            }
        }
    }

    public static void clear(final World world) {
        clearOverrides(world);
        ANIM.clear();
    }

    public static void clearAll() {
        OVERRIDES.clear();
        ANIM.clear();
    }

    /** 当前世界里的全部覆写（给客户端补推用）。 */
    public static Map<Long, Boolean> entries(final World world) {
        if (world == null) {
            return Map.of();
        }
        final Map<Long, Boolean> m = OVERRIDES.get(world.getRegistryKey());
        return m == null ? Map.of() : new HashMap<>(m);
    }

    public static boolean bypass() {
        return BYPASS.get();
    }

    public static void runBypassed(final Runnable action) {
        BYPASS.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            BYPASS.set(Boolean.FALSE);
        }
    }

    public static boolean isIsolated(final World world, final BlockPos pos) {
        return get(world, pos) != null;
    }

    /**
     * 覆写态下的开合进度（0~1）。
     *
     * <p>按<b>世界时间</b>推进，与帧率无关：{@code t = (now - start) / MOVE_TICKS}，
     * 中途改目标就从当前进度重新起步。之前用 {@code delta * 2} 是错的 ——
     * {@code getOpen} 收到的 {@code lastFrameDuration} 是 0~1 的 tick 增量，不是秒，
     * 结果一步就推到 1，看起来像闪现。
     */
    public static float progress(final World world, final BlockPos pos, final boolean open,
                                 final float tickDelta, final float currentProgress) {
        final long key = pos.asLong();
        final float target = open ? 0.97F : 0.0F;
        final float now = (float) (world.getTime() + tickDelta);

        float[] anim = ANIM.get(key);
        if (anim == null) {
            anim = new float[] {now, currentProgress, target};
            ANIM.put(key, anim);
        } else if (Math.abs(anim[2] - target) > 1.0E-4F) {
            // 目标变了：把「当前显示到哪」作为新起点
            final float t = Math.min(1.0F, Math.max(0.0F, (now - anim[0]) / MOVE_TICKS));
            final float current = anim[1] + (anim[2] - anim[1]) * t;
            anim[0] = now;
            anim[1] = current;
            anim[2] = target;
        }

        final float t = Math.min(1.0F, Math.max(0.0F, (now - anim[0]) / MOVE_TICKS));
        return anim[1] + (anim[2] - anim[1]) * t;
    }
}
