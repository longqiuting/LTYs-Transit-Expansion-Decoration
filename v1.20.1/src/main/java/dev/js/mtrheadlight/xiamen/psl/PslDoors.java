// 按站台控制屏蔽门：扫站台范围内的门方块实体，调 MTR 自己的 setOpen（动画/门灯都由它负责）。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 站台门控制。 */
public final class PslDoors {

    /** 站台 → 门位置（30 秒扫一次；每 tick 只对缓存里的门下发状态，避免反复扫方块）。 */
    private static final Map<String, Cache> CACHE = new HashMap<>();
    private static final long CACHE_TICKS = 600L;

    private PslDoors() {
    }

    private record Cache(List<BlockPos> doors, long tick) {
    }

    private static List<BlockPos> positions(final ServerWorld world, final long platformId) {
        final String key = world.getRegistryKey().getValue() + "#" + platformId;
        final Cache cached = CACHE.get(key);
        final long now = world.getTime();
        if (cached != null && now - cached.tick < CACHE_TICKS) {
            return cached.doors;
        }
        try {
            final RailwayData data = RailwayData.getInstance(world);
            if (data == null) {
                return List.of();
            }
            Platform platform = null;
            for (final Platform candidate : data.platforms) {
                if (candidate.id == platformId) {
                    platform = candidate;
                    break;
                }
            }
            if (platform == null) {
                return List.of();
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
            for (int x = minX - 2; x <= maxX + 2; x++) {
                for (int z = minZ - 2; z <= maxZ + 2; z++) {
                    for (int y = minY; y <= maxY + 4; y++) {
                        final BlockPos pos = new BlockPos(x, y, z);
                        if (world.getBlockEntity(pos) instanceof BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase) {
                            doors.add(pos);
                        }
                    }
                }
            }
            CACHE.put(key, new Cache(doors, now));
            return doors;
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl: could not collect the platform doors", t);
            return List.of();
        }
    }

    /**
     * 把整个站台的门打开 / 关上。
     *
     * <p>动画、门灯闪烁全部交给 MTR 自己的 {@code setOpen}；这里只负责找出「这个站台有哪些门」。
     * 只对「还没到目标状态」的门下发，避免每 tick 都重置门状态（那会让门卡在开一条缝一直抖）。
     *
     * @return 实际动了多少扇门（0 = 已经都在目标状态 / 没找到站台）
     */
    public static int setPlatformDoors(final World world, final long platformId, final boolean open) {
        if (!(world instanceof final ServerWorld serverWorld) || platformId == 0L) {
            return 0;
        }
        // MTR 的 open 是 0~32 的进度值（渲染 open/32），不是布尔：
        // 传 1 只等于「开了 1/32」= 一条缝。开门必须给 32。
        final int target = open ? 32 : 0;
        int changed = 0;
        for (final BlockPos pos : positions(serverWorld, platformId)) {
            final BlockEntity entity = serverWorld.getBlockEntity(pos);
            if (entity instanceof final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase door) {
                // 必须每 tick 重发：MTR 的 external grace 只有 2 tick，断了就会被 redstoneTick 归 0，
                // 而客户端的开合是向 open 插值的 → 表现成门卡在一条缝来回抖。
                door.setOpen(target);
                changed++;
            }
        }
        return changed;
    }

    /** 换世界/退出时清缓存。 */
    public static void clear() {
        CACHE.clear();
    }
}
