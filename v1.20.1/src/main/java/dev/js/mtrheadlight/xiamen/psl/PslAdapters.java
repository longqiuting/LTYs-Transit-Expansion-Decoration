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
        PslDoorOverride.runBypassed(() -> call(entity, "setLocalIsolation", false));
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
