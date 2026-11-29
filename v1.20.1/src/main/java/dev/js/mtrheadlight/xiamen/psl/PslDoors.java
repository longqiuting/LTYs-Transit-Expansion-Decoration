// 按站台控制屏蔽门：扫站台范围内的门方块实体，调 MTR 自己的 setOpen（动画/门灯都由它负责）。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.List;

/** 站台门控制。 */
public final class PslDoors {

    private PslDoors() {
    }

    /**
     * 把整个站台的门打开 / 关上。
     *
     * <p>动画、门灯闪烁全部交给 MTR 自己的 {@code setOpen}（它会跑 {@code applyOpen}/门状态机），
     * 这里只负责找出「这个站台有哪些门」。
     *
     * @return 实际动了多少扇门（0 = 没找到站台或这个站台没门）
     */
    public static int setPlatformDoors(final World world, final long platformId, final boolean open) {
        if (!(world instanceof final ServerWorld serverWorld) || platformId == 0L) {
            return 0;
        }
        try {
            final RailwayData data = RailwayData.getInstance(serverWorld);
            if (data == null) {
                return 0;
            }
            Platform platform = null;
            for (final Platform candidate : data.platforms) {
                if (candidate.id == platformId) {
                    platform = candidate;
                    break;
                }
            }
            if (platform == null) {
                return 0;
            }

            final BlockPos mid = platform.getMidPos();
            final List<BlockPos> positions = platform.getOrderedPositions(mid, true);
            int minX = mid.getX();
            int maxX = mid.getX();
            int minY = mid.getY();
            int maxY = mid.getY();
            int minZ = mid.getZ();
            int maxZ = mid.getZ();
            for (final BlockPos pos : positions) {
                minX = Math.min(minX, pos.getX());
                maxX = Math.max(maxX, pos.getX());
                minY = Math.min(minY, pos.getY());
                maxY = Math.max(maxY, pos.getY());
                minZ = Math.min(minZ, pos.getZ());
                maxZ = Math.max(maxZ, pos.getZ());
            }

            int changed = 0;
            for (int x = minX - 2; x <= maxX + 2; x++) {
                for (int z = minZ - 2; z <= maxZ + 2; z++) {
                    // 门是两格高：从站台高度往上找 4 格
                    for (int y = minY; y <= maxY + 4; y++) {
                        final BlockEntity entity = serverWorld.getBlockEntity(new BlockPos(x, y, z));
                        if (entity instanceof final BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase door) {
                            // 屏蔽门上下两格共用一个门状态：只认下半格，
                            // 上下都调会互相覆盖 → 表现成「抖一下、开条缝又关上」
                            final BlockState doorState = serverWorld.getBlockState(
                                    new BlockPos(x, y, z));
                            if (doorState.contains(net.minecraft.state.property.Properties.DOUBLE_BLOCK_HALF)
                                    && doorState.get(net.minecraft.state.property.Properties.DOUBLE_BLOCK_HALF)
                                    != DoubleBlockHalf.LOWER) {
                                continue;
                            }
                            door.setOpen(open ? 1 : 0);
                            changed++;
                        }
                    }
                }
            }
            return changed;
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl: could not drive the platform doors", t);
            return 0;
        }
    }
}
