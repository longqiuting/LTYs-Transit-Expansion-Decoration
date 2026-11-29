// 隔离态的屏蔽门覆写：PSL 隔离时门由面板决定，列车怎么开都不影响（参考方速的 doorProgress 覆写思路）。
package dev.js.mtrheadlight.xiamen.psl;

import net.minecraft.registry.RegistryKey;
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
    /** 客户端动画进度（0~1），按门位置。 */
    private static final Map<Long, Float> CLIENT_PROGRESS = new HashMap<>();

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

    public static Boolean get(final World world, final BlockPos pos) {
        if (world == null) {
            return null;
        }
        final Map<Long, Boolean> m = OVERRIDES.get(world.getRegistryKey());
        return m == null ? null : m.get(pos.asLong());
    }

    public static void clear(final World world) {
        if (world != null) {
            final Map<Long, Boolean> m = OVERRIDES.get(world.getRegistryKey());
            if (m != null) {
                m.clear();
            }
        }
    }

    public static void clearAll() {
        OVERRIDES.clear();
        CLIENT_PROGRESS.clear();
    }

    /** 覆写态下的开合进度（0~1），自己插值，速度与 MTR 红石门一致（每 tick 2/32）。 */
    public static float progress(final BlockPos pos, final boolean open, final float delta) {
        final long key = pos.asLong();
        final float target = open ? 0.97F : 0.0F;
        final float current = CLIENT_PROGRESS.getOrDefault(key, 0.0F);
        final float step = Math.max(0.015F, delta * 2.0F);
        float next = current;
        if (current < target) {
            next = Math.min(target, current + step);
        } else if (current > target) {
            next = Math.max(target, current - step);
        }
        CLIENT_PROGRESS.put(key, next);
        return next;
    }
}
