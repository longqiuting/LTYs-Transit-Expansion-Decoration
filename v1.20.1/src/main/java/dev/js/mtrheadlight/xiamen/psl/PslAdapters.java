// 第三方屏蔽门适配（软依赖）：方速的门方块实体实现 IPlatformDoor，用反射驱动，装没装都不影响主流程。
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

    /** 直接推门的目标状态（隔离期间由 PSL 驱动）。 */
    public static void apply(final World world, final BlockPos pos, final boolean open) {
        final BlockEntity entity = world.getBlockEntity(pos);
        if (!isFangsuDoor(entity)) {
            return;
        }
        PslDoorOverride.runBypassed(() -> {
            try {
                setDoorTarget.invoke(entity, open);
                setDoorValue.invoke(entity, open ? 1.0F : 0.0F);
            } catch (final Throwable t) {
                LteLog.LOGGER.warn("[lte] psl: could not drive a fangsu door at {}", pos, t);
            }
        });
    }
}
