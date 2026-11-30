// 第三方屏蔽门适配（软依赖）。方速的门自己就带本地隔离开关，直接用它那套，不必硬顶。
package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Env;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 方速（fangsu）/ metropolis 屏蔽门的桥 —— 全部走反射，<b>软依赖</b>。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslAdapters.java} 一一对应）：
 * {@code FabricLoader.getInstance().isModLoaded} → {@link Env#isModLoaded}，
 * {@code World} → {@link Level}（metropolis 的 {@code setOpenState} 签名里也是
 * {@code net.minecraft.world.level.Level}），{@code isChunkLoaded} → {@code hasChunkAt}。
 *
 * <p>未安装 fangsu / metropolis 时 {@link #probe()} 直接返回，两套适配器都是 null，
 * {@code isFangsuDoor / isMetropolisDoor} 恒 false —— 不会因为缺类而加载失败。
 */
public final class PslAdapters {

    private static boolean probed;
    private static Class<?> doorInterface;
    private static Class<?> metroInterface;
    private static Method metrodSetOpenState;
    private static final Map<Class<?>, Object[]> CLASS_CACHE = new ConcurrentHashMap<>();
    private static final Map<Long, Float> HOST_PROGRESS = new ConcurrentHashMap<>();
    private static final Map<Long, Boolean> FANGSU_ISOLATED = new ConcurrentHashMap<>();
    private static final Map<Long, Float> METRO_PROGRESS = new ConcurrentHashMap<>();
    private static Method setDoorTarget;
    private static Method setDoorValue;

    private PslAdapters() {
    }

    private static void probe() {
        if (probed) {
            return;
        }
        probed = true;
        if (!Env.isModLoaded("fangsu")) {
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
        if (Env.isModLoaded("metropolis")) {
            try {
                metroInterface = Class.forName("team.dovecotmc.metropolis.block.interfaces.IBlockPlatformDoor");
                metrodSetOpenState = metroInterface.getMethod("setOpenState", boolean.class, float.class,
                        Level.class, BlockPos.class, BlockState.class);
            } catch (final Throwable t) {
                LteLog.LOGGER.info("[lte] psl: metropolis door adapter unavailable ({})", t.toString());
                metroInterface = null;
            }
        }
    }

    /** 这个方块是不是 metropolis 的屏蔽门。 */
    public static boolean isMetropolisDoor(final Level world, final BlockPos pos) {
        probe();
        return metroInterface != null && world != null && world.hasChunkAt(pos)
                && metroInterface.isInstance(world.getBlockState(pos).getBlock());
    }

    /**
     * metropolis 的门：它只有 setOpenState(open, openValue, ...)，openValue 是 0~1 的进度。
     * 这里按每次调用推进 0.25（PSL 每 2 tick 调一次 ≈ 0.5 s 走完），和它列车那套手感接近。
     */
    public static void applyMetropolis(final Level world, final BlockPos pos, final boolean open) {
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

    private static void setField(final Object target, final String name, final Object value) {
        try {
            final Field field = findField(target.getClass(), name);
            if (field != null) {
                field.setAccessible(true);
                field.set(target, value);
            }
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] psl: could not set fangsu field {}", name, t);
        }
    }

    private static Object getField(final Object target, final String name) {
        try {
            final Field field = findField(target.getClass(), name);
            if (field != null) {
                field.setAccessible(true);
                return field.get(target);
            }
        } catch (final Throwable ignored) {
            // 没有这个字段就当作不知道
        }
        return null;
    }

    private static Field findField(final Class<?> type, final String name) {
        final Object[] cached = CLASS_CACHE.computeIfAbsent(type, t -> new Object[6]);
        final int slot = switch (name) {
            case "isolation" -> 0;
            case "doorTarget" -> 1;
            case "doorValue" -> 2;
            default -> -1;
        };
        if (slot >= 0 && cached[slot] instanceof final Field field) {
            return field;
        }
        final Field found = scanField(type, name);
        if (slot >= 0) {
            cached[slot] = found;
        }
        return found;
    }

    private static Field scanField(final Class<?> type, final String name) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (final NoSuchFieldException ignored) {
                // 往父类找
            }
        }
        return null;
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
    public static void apply(final Level world, final BlockPos pos, final boolean open) {
        final BlockEntity entity = world.getBlockEntity(pos);
        if (!isFangsuDoor(entity)) {
            return;
        }
        if (scanField(entity.getClass(), "isolation") == null) {
            // 不是 screendoor 那种带本地隔离的门（例如曲线站台的 AutoPlatformComponent）：
            // 它只有 setDoorTarget/setDoorValue，按 host 目标 + 自己插值推
            final long key = pos.asLong();
            final float target = open ? 1.0F : 0.0F;
            final float current = HOST_PROGRESS.getOrDefault(key, open ? 0.0F : 1.0F);
            final float next = open ? Math.min(target, current + 0.25F) : Math.max(target, current - 0.25F);
            HOST_PROGRESS.put(key, next);
            PslDoorOverride.runBypassed(() -> {
                invoke(entity, setDoorTarget, open);
                invoke(entity, setDoorValue, next);
            });
            return;
        }

        PslDoorOverride.runBypassed(() -> {
            // isolation 要写进它的 extraConfigs（否则它自己的同步/重载会把隔离冲掉 → 时开时关），
            // 但只在「从没隔离 → 隔离」时写一次：重复写会重算 dispDoorValue，动画会抖。
            if (!Boolean.TRUE.equals(FANGSU_ISOLATED.get(pos.asLong()))) {
                setField(entity, "isolation", Boolean.TRUE);
                setExtra(entity, "isolation", "true");
                FANGSU_ISOLATED.put(pos.asLong(), Boolean.TRUE);
            }
            setField(entity, "doorTarget", open);
            final Object raw = getField(entity, "doorValue");
            final float from = raw instanceof final Float f ? f : (open ? 0.0F : 1.0F);
            final float next = open ? Math.min(1.0F, from + 0.25F) : Math.max(0.0F, from - 0.25F);
            setField(entity, "doorValue", next);
        });
    }

    /** 复位：关掉本地隔离，门交还给列车。 */
    public static void release(final Level world, final BlockPos pos) {
        final BlockEntity entity = world.getBlockEntity(pos);
        if (!isFangsuDoor(entity)) {
            return;
        }
        PslDoorOverride.runBypassed(() -> {
            setField(entity, "isolation", Boolean.FALSE);
            setExtra(entity, "isolation", "false");
            FANGSU_ISOLATED.remove(pos.asLong());
            // 交还列车：把门自己的瞬时状态清干净，否则会停在上一帧
            call(entity, "setLocalDoorOpenOverride", false);
            callVoid(entity, "resetDoorState");
            HOST_PROGRESS.remove(pos.asLong());
            // 曲线站台的门（AutoPlatformComponent）没有隔离字段：复位时把目标推回关，别停在开位
            invoke(entity, setDoorTarget, Boolean.FALSE);
        });
    }

    /** 方速的 FunctionalObjBlockEntity 用 extraConfigs 存状态（同步走这张表）。 */
    private static boolean setExtra(final Object target, final String key, final String value) {
        try {
            final Method method = target.getClass()
                    .getMethod("setExtraConfig", String.class, String.class);
            method.invoke(target, key, value);
            return true;
        } catch (final Throwable t) {
            return false;
        }
    }

    private static void callVoid(final Object target, final String name) {
        try {
            target.getClass().getMethod(name).invoke(target);
        } catch (final Throwable ignored) {
            // 没有这个方法就算了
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
