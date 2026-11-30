// 同一站台可能有多个 PSL：把它们登记起来，谁操作都把状态同步给其他的（等于一个站台一套状态）。
package dev.js.mtrheadlight.xiamen.psl;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * 站台 → PSL 位置。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslRegistry.java} 一一对应）：
 * {@code World#getRegistryKey()} → {@link Level#dimension()}。其余逻辑逐行相同 ——
 * {@link #peers} 决定「同站台多个 PSL 同步」的范围，面板动作后由 {@code PslNet#mirror} 逐个写状态。
 */
public final class PslRegistry {

    private static final Map<ResourceKey<Level>, Map<Long, Set<BlockPos>>> BY_PLATFORM =
            new ConcurrentHashMap<>();

    private PslRegistry() {
    }

    public static void register(final Level world, final long platformId, final BlockPos pos) {
        if (world == null || platformId == 0L) {
            return;
        }
        BY_PLATFORM.computeIfAbsent(world.dimension(), k -> new ConcurrentHashMap<>())
                .computeIfAbsent(platformId, k -> ConcurrentHashMap.newKeySet())
                .add(pos.immutable());
    }

    public static void unregister(final Level world, final BlockPos pos) {
        if (world == null) {
            return;
        }
        final Map<Long, Set<BlockPos>> map = BY_PLATFORM.get(world.dimension());
        if (map == null) {
            return;
        }
        for (final Set<BlockPos> set : map.values()) {
            set.remove(pos);
        }
    }

    /** 同一站台上除自己以外的 PSL。 */
    public static Set<BlockPos> peers(final Level world, final long platformId, final BlockPos except) {
        if (world == null || platformId == 0L) {
            return Set.of();
        }
        final Map<Long, Set<BlockPos>> map = BY_PLATFORM.get(world.dimension());
        if (map == null) {
            return Set.of();
        }
        final Set<BlockPos> set = map.get(platformId);
        if (set == null) {
            return Set.of();
        }
        final Set<BlockPos> result = ConcurrentHashMap.newKeySet();
        for (final BlockPos pos : set) {
            if (!pos.equals(except)) {
                result.add(pos);
            }
        }
        return result;
    }

    public static void clear() {
        BY_PLATFORM.clear();
    }
}
