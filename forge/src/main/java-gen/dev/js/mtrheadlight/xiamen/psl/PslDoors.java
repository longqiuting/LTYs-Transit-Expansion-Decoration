// 按站台控制屏蔽门：隔离时用「覆写」而不是硬顶 setOpen —— 列车怎么开都改不动门（参考方速的做法）。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 站台门控制。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslDoors.java} 一一对应）：
 * {@code BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase} → 同名（MTR 自己的类名不变），
 * {@code ServerWorld} → {@link ServerLevel}，{@code world.getTime()} → {@code getGameTime()}，
 * {@code getRegistryKey().getValue()} → {@code dimension().location()}。
 *
 * <p><b>端门不接入 PSL</b>：收集时只认 {@link BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase}
 * （屏蔽门扇），端门（{@code BlockPSDAPGBase} 家族里没有这个方块实体的那些）永远不会进这张表，
 * 因此隔离既不会锁端门，列车也照常开关端门 —— 与 Fabric 侧一致。
 */
public final class PslDoors {

    /** 站台 → 门位置（30 秒扫一次，避免反复遍历方块）。 */
    private static final Map<String, Cache> CACHE = new HashMap<>();
    private static final long CACHE_TICKS = 600L;

    private PslDoors() {
    }

    private static final Cache EMPTY = new Cache(List.of(), List.of(), 0L);

    private record Cache(List<BlockPos> doors, List<BlockPos> thirdParty, long tick) {
    }

    private static Cache cacheOf(final ServerLevel world, final long platformId) {
        final String key = world.dimension().location() + "#" + platformId;
        final Cache cached = CACHE.get(key);
        final long now = world.getGameTime();
        if (cached != null && now - cached.tick < CACHE_TICKS) {
            return cached;
        }
        try {
            final RailwayData data = RailwayData.getInstance(world);
            if (data == null) {
                return EMPTY;
            }
            Platform platform = null;
            for (final Platform candidate : data.platforms) {
                if (candidate.id == platformId) {
                    platform = candidate;
                    break;
                }
            }
            if (platform == null) {
                return EMPTY;
            }
            final BlockPos mid = platform.getMidPos();
            final List<BlockPos> ordered = platform.getOrderedPositions(mid, true);
            int minX = mid.getX();
            int maxX = mid.getX();
            int minY = mid.getY();
            int maxY = mid.getY();
            int minZ = mid.getZ();
            int maxZ = mid.getZ();
            for (final BlockPos pos : ordered) {
                minX = Math.min(minX, pos.getX());
                maxX = Math.max(maxX, pos.getX());
                minY = Math.min(minY, pos.getY());
                maxY = Math.max(maxY, pos.getY());
                minZ = Math.min(minZ, pos.getZ());
                maxZ = Math.max(maxZ, pos.getZ());
            }
            final List<BlockPos> doors = new ArrayList<>();
            final List<BlockPos> thirdParty = new ArrayList<>();
            // 曲线站台生成器摆出来的门可能稍微出界，留 4 格余量
            for (int x = minX - 4; x <= maxX + 4; x++) {
                for (int z = minZ - 4; z <= maxZ + 4; z++) {
                    for (int y = minY; y <= maxY + 4; y++) {
                        final BlockPos pos = new BlockPos(x, y, z);
                        final BlockEntity candidate = world.getBlockEntity(pos);
                        if (candidate instanceof BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase) {
                            doors.add(pos);
                        } else if (PslAdapters.isFangsuDoor(candidate)
                                || PslAdapters.isMetropolisDoor(world, pos)) {
                            // 第三方门：驱动要走反射，单独记，别混在 MTR 那批里每 tick 白跑
                            doors.add(pos);
                            thirdParty.add(pos);
                        }
                    }
                }
            }
            final Cache result = new Cache(doors, thirdParty, now);
            CACHE.put(key, result);
            return result;
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl: could not collect the platform doors", t);
            return EMPTY;
        }
    }

    /**
     * 隔离态：把整个站台的门锁定到指定状态。
     *
     * <p>不调用 MTR 的 {@code setOpen} —— 那个只保活 2 tick，列车该开还是会开。
     * 这里给每扇门登记一条「覆写」，{@code getOpen}/{@code isOpen}/{@code getOpenValue} 的
     * mixin 会优先用它，表现上就是列车进站开门时这些门完全不动（门灯也不跟列车闪）。
     *
     * @param notify 是否把这批门的覆写同步给客户端（面板操作时同步，定期刷新时不用）
     */
    public static int applyIsolation(final Level world, final long platformId, final boolean open,
                                     final boolean notify) {
        if (!(world instanceof final ServerLevel serverWorld) || platformId == 0L) {
            return 0;
        }
        final Cache cache = cacheOf(serverWorld, platformId);
        final List<BlockPos> doors = cache.doors();
        for (final BlockPos pos : doors) {
            PslDoorOverride.put(serverWorld, pos, open);
        }
        for (final BlockPos pos : cache.thirdParty()) {
            PslAdapters.apply(serverWorld, pos, open);
            PslAdapters.applyMetropolis(serverWorld, pos, open);
        }
        if (notify && !doors.isEmpty()) {
            PslNet.sendDoors(serverWorld, doors, open);
        }
        return doors.size();
    }

    /** 复位：撤掉覆写，门回到 MTR 自己的状态机（跟列车走）。 */
    public static void clearIsolation(final Level world, final long platformId) {
        if (!(world instanceof final ServerLevel serverWorld) || platformId == 0L) {
            return;
        }
        final Cache cache = cacheOf(serverWorld, platformId);
        final List<BlockPos> doors = cache.doors();
        for (final BlockPos pos : doors) {
            PslDoorOverride.remove(serverWorld, pos);
            PslAdapters.release(serverWorld, pos);
            PslAdapters.releaseMetropolis(pos);
        }
        PslNet.sendDoors(serverWorld, doors, null);
    }

    /** 换世界/退出时清缓存。 */
    public static void clearCache() {
        CACHE.clear();
    }

    /** 门方块实体是否还是屏蔽门（渲染/判定用）。 */
    public static boolean isDoor(final Level world, final BlockPos pos) {
        final BlockEntity entity = world.getBlockEntity(pos);
        return entity instanceof BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase;
    }
}
