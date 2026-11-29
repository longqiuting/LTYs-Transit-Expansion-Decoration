// 第三方屏蔽门适配（软依赖）。方速的门自己就带本地隔离开关，直接用它那套，不必硬顶。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.lang.reflect.Method;

/** 方速（fangsu）屏蔽门的桥。 */
public final class PslAdapters {

    private static boolean probed;
    private static Class<?> doorInterface;
    private static Class<?> metroInterface;
    private static Method metrodSetOpenState;
    private static final java.util.Map<Long, Float> METRO_PROGRESS = new java.util.concurrent.ConcurrentHashMap<>();
    private static Method setDoorTarget;
    private static Method setDoorValue;

    private PslAdapters() {
    }

    private static void probe() {
        if (probed) {
            return;
        }
        probed = true;
        if (!FabricLoader.getInstance().isModLoaded("fangsu")) {
            return;
        }
        try {
            doorInterface = Class.forName("com.fangsu.blockEntities.IPlatformDoor");
            setDoorTarget = doorInterface.getMethod("setDoorTarget", boolean.class);
            setDoorValue = doorInterface.getMethod("setDoorValue", float.class);
        } catch (final Throwable t) {
            LteLog.LOGGER.info("[lte] psl: fangsu door adapter unavailable ({})", t.toString());
            doorInterface = null;
        }
        if (FabricLoader.getInstance().isModLoaded("metropolis")) {
            try {
                metroInterface = Class.forName("team.dovecotmc.metropolis.block.interfaces.IBlockPlatformDoor");
                metrodSetOpenState = metroInterface.getMethod("setOpenState", boolean.class, float.class,
                        World.class, BlockPos.class, net.minecraft.block.BlockState.class);
            } catch (final Throwable t) {
                LteLog.LOGGER.info("[lte] psl: metropolis door adapter unavailable ({})", t.toString());
                metroInterface = null;
            }
        }
    }

    /** 这个方块是不是 metropolis 的屏蔽门。 */
    public static boolean isMetropolisDoor(final World world, final BlockPos pos) {
        probe();
        return metroInterface != null && world != null && world.isChunkLoaded(pos)
                && metroInterface.isInstance(world.getBlockState(pos).getBlock());
    }

    /**
     * metropolis 的门：它只有 setOpenState(open, openValue, ...)，openValue 是 0~1 的进度。
     * 这里按每次调用推进 0.25（PSL 每 2 tick 调一次 ≈ 0.5 s 走完），和它列车那套手感接近。
     */
    public static void applyMetropolis(final World world, final BlockPos pos, final boolean open) {
        if (!isMetropolisDoor(world, pos)) {
            return;
        }
        final long key = pos.asLong();
        final float target = open ? 1.0F : 0.0F;
        final float current = METRO_PROGRESS.getOrDefault(key, open ? 0.0F : 1.0F);
        final float next = open ? Math.min(target, current + 0.25F) : Math.max(target, current - 0.25F);
        METRO_PROGRESS.put(key, next);
        PslDoorOverride.runBypassed(() -> {
            try {
                metrodSetOpenState.invoke(world.getBlockState(pos).getBlock(), open, next,
                        world, pos, world.getBlockState(pos));
            } catch (final Throwable t) {
                LteLog.LOGGER.warn("[lte] psl: could not drive a metropolis door at {}", pos, t);
            }
        });
    }

    /** 复位时把进度表清掉（门的实际状态交还列车）。 */
    public static void releaseMetropolis(final BlockPos pos) {
        METRO_PROGRESS.remove(pos.asLong());
    }

    /** 这个方块实体是不是方速的门。 */
    public static boolean isFangsuDoor(final BlockEntity entity) {
        probe();
        return doorInterface != null && entity != null && doorInterface.isInstance(entity);
    }

    /**
     * 隔离：打开门自带的「本地隔离」开关（{@code isLocked()} 会变 true，列车扫门时直接跳过），
     * 再用 {@code doorOpenOverride} 决定这扇门开着还是关着。
     */
    public static void apply(final World world, final BlockPos pos, final boolean open) {
        final BlockEntity entity = world.getBlockEntity(pos);
        if (!isFangsuDoor(entity)) {
            return;
        }
        PslDoorOverride.runBypassed(() -> {
            // 先写它的配置表（会走同步），再写字段让本端立刻生效
            setExtra(entity, "isolation", "true");
            setExtra(entity, "doorOpenOverride", String.valueOf(open));
            final boolean isolated = call(entity, "setLocalIsolation", true);
            final boolean overridden = call(entity, "setLocalDoorOpenOverride", open);
            if (!isolated || !overridden) {
                // 老版本没有本地隔离字段：退回直接推目标
                invoke(entity, setDoorTarget, open);
                invoke(entity, setDoorValue, open ? 1.0F : 0.0F);
            }
        });
    }

    /** 复位：关掉本地隔离，门交还给列车。 */
    public static void release(final World world, final BlockPos pos) {
        final BlockEntity entity = world.getBlockEntity(pos);
        if (!isFangsuDoor(entity)) {
            return;
        }
        PslDoorOverride.runBypassed(() -> {
            setExtra(entity, "isolation", "false");
            call(entity, "setLocalIsolation", false);
        });
    }

    /** 方速的 FunctionalObjBlockEntity 用 extraConfigs 存状态（同步走这张表）。 */
    private static boolean setExtra(final Object target, final String key, final String value) {
        try {
            final java.lang.reflect.Method method = target.getClass()
                    .getMethod("setExtraConfig", String.class, String.class);
            method.invoke(target, key, value);
            return true;
        } catch (final Throwable t) {
            return false;
        }
    }

    private static boolean call(final Object target, final String name, final boolean value) {
        try {
            final Method method = target.getClass().getMethod(name, boolean.class);
            method.invoke(target, value);
            return true;
        } catch (final Throwable t) {
            return false;
        }
    }

    private static void invoke(final Object target, final Method method, final Object value) {
        if (method == null) {
            return;
        }
        try {
            method.invoke(target, value);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl: could not drive a fangsu door", t);
        }
    }
}
