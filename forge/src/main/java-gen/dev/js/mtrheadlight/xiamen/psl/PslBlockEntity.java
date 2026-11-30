// PSL 的方块实体：记「隔离/复位」和它绑定的站台；门由 PslDoors 按站台扫。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 一个 PSL 的状态：隔离中？绑在哪个站台？
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslBlockEntity.java} 一一对应）：
 * {@code readNbt / writeNbt} → {@link #load} / {@link #saveAdditional}，
 * {@code markDirty} → {@link #setChanged}，
 * {@code world.updateListeners(pos, s, s, 3)} → {@code level.sendBlockUpdated(...)},
 * {@code world.markDirty(pos)} → {@code level.blockEntityChanged(pos)}，
 * {@code toUpdatePacket / toInitialChunkDataNbt} → {@link #getUpdatePacket} / {@link #getUpdateTag}。
 */
public class PslBlockEntity extends BlockEntity {

    private static final String TAG_ISOLATE = "Isolate";
    private static final String TAG_PLATFORM = "PlatformId";
    private static final String TAG_DESIRED = "DesiredOpen";

    /** true = 隔离（门跟 PSL 按钮走）；false = 复位（门跟列车走）。 */
    private boolean isolate;
    /** 绑定的站台 id（0 = 没绑上，面板里会提示）。 */
    private long platformId;
    /** 隔离时希望门开着还是关着（列车不管）。 */
    private boolean desiredOpen;
    private int tickCounter;
    /** 上一 tick 是否处于隔离（用于复位时撤掉覆写）。 */
    private boolean wasIsolated;
    /** 本次会话是否已把隔离状态同步给客户端。 */
    private boolean notified;

    public PslBlockEntity(final BlockPos pos, final BlockState state) {
        super(PslObjects.entityType(), pos, state);
    }

    public boolean isolated() {
        return this.isolate;
    }

    public long platformId() {
        return this.platformId;
    }

    /** 面板里「选择站台」选的（0 = 清空）。 */
    public void setPlatformId(final long id) {
        this.platformId = id;
        this.setChanged();
        this.sync();
    }

    public boolean desiredOpen() {
        return this.desiredOpen;
    }

    public void setDesiredOpen(final boolean value) {
        this.desiredOpen = value;
        this.setChanged();
    }

    /** 隔离时每 2 tick 重新下发一次：MTR 的外部控制只保活一小段时间，不重发门会自己关回去。 */
    public static void tick(final Level world, final BlockPos pos, final BlockState state,
                            final PslBlockEntity entity) {
        if (world.isClientSide) {
            return;
        }
        PslRegistry.register(world, entity.platformId, pos);
        if (!entity.isolate) {
            if (entity.wasIsolated) {
                entity.wasIsolated = false;
                PslDoors.clearIsolation(world, entity.platformId);
            }
            return;
        }
        if (!entity.notified) {
            entity.notified = true;
            entity.wasIsolated = true;
            PslDoors.applyIsolation(world, entity.platformId, entity.desiredOpen, true);
            return;
        }
        entity.wasIsolated = true;
        // 每 2 tick 刷新一次：MTR 门只是写覆写表；方速曲线站台的门没本地隔离字段，需要持续推目标
        if (++entity.tickCounter < 2) {
            return;
        }
        entity.tickCounter = 0;
        PslDoors.applyIsolation(world, entity.platformId, entity.desiredOpen, false);
    }

    public void setIsolate(final boolean value) {
        this.isolate = value;
        this.setChanged();
        this.sync();
    }

    /** 放下时把 PSL 绑到它所处的站台（MTR 的站台数据里查）。 */
    public void bindPlatform(final Level world, final BlockPos pos) {
        if (world.isClientSide) {
            return;
        }
        try {
            final RailwayData data = RailwayData.getInstance(world);
            if (data == null) {
                return;
            }
            // ① DEP 那套近距离查找（PSL 贴在站台边上，坐标本身往往不是站台方块）
            long found = 0L;
            try {
                found = RailwayData.getClosePlatformId(data.platforms, data.dataCache, pos, 8, 6, 6);
            } catch (final Throwable ignored) {
                found = 0L;
            }
            // ② 退回「坐标正好是站台方块」的精确匹配
            if (found == 0L) {
                final Platform platform = RailwayData.getPlatformByPos(data.platforms, pos);
                if (platform != null) {
                    found = platform.id;
                }
            }
            if (found != 0L) {
                this.platformId = found;
                this.setChanged();
                this.sync();
            }
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] psl: could not bind a platform", t);
        }
    }

    private void sync() {
        final Level world = this.getLevel();
        if (world == null || world.isClientSide) {
            return;
        }
        final BlockState state = this.getBlockState();
        world.sendBlockUpdated(this.getBlockPos(), state, state, 3);
        world.blockEntityChanged(this.getBlockPos());
    }

    @Override
    public void load(final CompoundTag nbt) {
        super.load(nbt);
        this.isolate = nbt.getBoolean(TAG_ISOLATE);
        this.platformId = nbt.getLong(TAG_PLATFORM);
        this.desiredOpen = nbt.getBoolean(TAG_DESIRED);
    }

    @Override
    protected void saveAdditional(final CompoundTag nbt) {
        super.saveAdditional(nbt);
        nbt.putBoolean(TAG_ISOLATE, this.isolate);
        nbt.putLong(TAG_PLATFORM, this.platformId);
        nbt.putBoolean(TAG_DESIRED, this.desiredOpen);
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return this.saveWithoutMetadata();
    }
}
