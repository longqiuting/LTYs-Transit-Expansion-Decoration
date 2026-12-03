package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import dev.js.mtrheadlight.forge.platform.Env;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class PslAdapters {
   private static boolean probed;
   private static Class<?> doorInterface;
   private static Class<?> metroInterface;
   private static Method metrodSetOpenState;
   private static final Map<Class<?>, Object[]> CLASS_CACHE = new ConcurrentHashMap();
   private static final Map<Long, Float> HOST_PROGRESS = new ConcurrentHashMap();
   private static final Map<Long, Boolean> FANGSU_ISOLATED = new ConcurrentHashMap();
   private static final Map<Long, Float> METRO_PROGRESS = new ConcurrentHashMap();
   private static Method setDoorTarget;
   private static Method setDoorValue;

   private PslAdapters() {
   }

   private static void probe() {
      if (!probed) {
         probed = true;
         if (Env.isModLoaded("fangsu")) {
            try {
               doorInterface = Class.forName("com.fangsu.blockEntities.IPlatformDoor");
               setDoorTarget = doorInterface.getMethod("setDoorTarget", Boolean.TYPE);
               setDoorValue = doorInterface.getMethod("setDoorValue", Float.TYPE);
            } catch (Throwable var2) {
               LteLog.LOGGER.info("[lte] psl: fangsu door adapter unavailable ({})", var2.toString());
               doorInterface = null;
            }

            if (Env.isModLoaded("metropolis")) {
               try {
                  metroInterface = Class.forName("team.dovecotmc.metropolis.block.interfaces.IBlockPlatformDoor");
                  metrodSetOpenState = metroInterface.getMethod("setOpenState", Boolean.TYPE, Float.TYPE, Level.class, BlockPos.class, BlockState.class);
               } catch (Throwable var1) {
                  LteLog.LOGGER.info("[lte] psl: metropolis door adapter unavailable ({})", var1.toString());
                  metroInterface = null;
               }
            }

         }
      }
   }

   public static boolean isMetropolisDoor(Level world, BlockPos pos) {
      probe();
      return metroInterface != null && world != null && world.hasChunkAt(pos) && metroInterface.isInstance(world.getBlockState(pos).getBlock());
   }

   public static void applyMetropolis(Level world, BlockPos pos, boolean open) {
      if (isMetropolisDoor(world, pos)) {
         long key = pos.asLong();
         float target = open ? 1.0F : 0.0F;
         float current = METRO_PROGRESS.getOrDefault(key, open ? 0.0F : 1.0F);
         float next = open ? Math.min(target, current + 0.25F) : Math.max(target, current - 0.25F);
         METRO_PROGRESS.put(key, next);
         PslDoorOverride.runBypassed(() -> {
            try {
               metrodSetOpenState.invoke(world.getBlockState(pos).getBlock(), open, next, world, pos, world.getBlockState(pos));
            } catch (Throwable var5) {
               LteLog.LOGGER.warn("[lte] psl: could not drive a metropolis door at {}", pos, var5);
            }

         });
      }
   }

   private static void setField(Object target, String name, Object value) {
      try {
         Field field = findField(target.getClass(), name);
         if (field != null) {
            field.setAccessible(true);
            field.set(target, value);
         }
      } catch (Throwable var4) {
         LteLog.LOGGER.warn("[lte] psl: could not set fangsu field {}", name, var4);
      }

   }

   private static Object getField(Object target, String name) {
      try {
         Field field = findField(target.getClass(), name);
         if (field != null) {
            field.setAccessible(true);
            return field.get(target);
         }
      } catch (Throwable var3) {
      }

      return null;
   }

   private static Field findField(Class<?> type, String name) {
      Object[] cached = CLASS_CACHE.computeIfAbsent(type, (t) -> new Object[6]);
      byte var10000;
      switch(name) {
      case "isolation":
         var10000 = 0;
         break;
      case "doorTarget":
         var10000 = 1;
         break;
      case "doorValue":
         var10000 = 2;
         break;
      default:
         var10000 = -1;
      }

      int slot = var10000;
      if (slot >= 0) {
         Object var7 = cached[slot];
         if (var7 instanceof Field) {
            Field field = (Field)var7;
            return field;
         }
      }

      Field found = scanField(type, name);
      if (slot >= 0) {
         cached[slot] = found;
      }

      return found;
   }

   private static Field scanField(Class<?> type, String name) {
      for(Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
         try {
            return c.getDeclaredField(name);
         } catch (NoSuchFieldException ignored) {
            // 往父类找（反编译把空 catch 丢了）
         }
      }

      return null;
   }

   public static void releaseMetropolis(BlockPos pos) {
      METRO_PROGRESS.remove(pos.asLong());
   }

   public static boolean isFangsuDoor(BlockEntity entity) {
      probe();
      return doorInterface != null && entity != null && doorInterface.isInstance(entity);
   }

   public static void apply(Level world, BlockPos pos, boolean open) {
      BlockEntity entity = world.getBlockEntity(pos);
      if (isFangsuDoor(entity)) {
         if (findField(entity.getClass(), "isolation") == null) {
            long key = pos.asLong();
            float target = open ? 1.0F : 0.0F;
            float current = HOST_PROGRESS.getOrDefault(key, open ? 0.0F : 1.0F);
            float next = open ? Math.min(target, current + 0.25F) : Math.max(target, current - 0.25F);
            HOST_PROGRESS.put(key, next);
            PslDoorOverride.runBypassed(() -> {
               invoke(entity, setDoorTarget, open);
               invoke(entity, setDoorValue, next);
            });
         } else {
            PslDoorOverride.runBypassed(() -> {
               if (!Boolean.TRUE.equals(FANGSU_ISOLATED.get(pos.asLong()))) {
                  setField(entity, "isolation", Boolean.TRUE);
                  setExtra(entity, "isolation", "true");
                  FANGSU_ISOLATED.put(pos.asLong(), Boolean.TRUE);
               }

               setField(entity, "doorTarget", open);
               Object raw = getField(entity, "doorValue");
               float var10000;
               if (raw instanceof Float) {
                  Float f = (Float)raw;
                  var10000 = f;
               } else {
                  var10000 = open ? 0.0F : 1.0F;
               }

               float from = var10000;
               float next = open ? Math.min(1.0F, from + 0.25F) : Math.max(0.0F, from - 0.25F);
               setField(entity, "doorValue", next);
            });
         }
      }
   }

   public static void release(Level world, BlockPos pos) {
      BlockEntity entity = world.getBlockEntity(pos);
      if (isFangsuDoor(entity)) {
         PslDoorOverride.runBypassed(() -> {
            setField(entity, "isolation", Boolean.FALSE);
            setExtra(entity, "isolation", "false");
            FANGSU_ISOLATED.remove(pos.asLong());
            call(entity, "setLocalDoorOpenOverride", false);
            callVoid(entity, "resetDoorState");
            HOST_PROGRESS.remove(pos.asLong());
            invoke(entity, setDoorTarget, Boolean.FALSE);
         });
      }
   }

   private static boolean setExtra(Object target, String key, String value) {
      try {
         Method method = target.getClass().getMethod("setExtraConfig", String.class, String.class);
         method.invoke(target, key, value);
         return true;
      } catch (Throwable var4) {
         return false;
      }
   }

   private static void callVoid(Object target, String name) {
      try {
         target.getClass().getMethod(name).invoke(target);
      } catch (Throwable var3) {
      }

   }

   private static boolean call(Object target, String name, boolean value) {
      try {
         Method method = target.getClass().getMethod(name, Boolean.TYPE);
         method.invoke(target, value);
         return true;
      } catch (Throwable var4) {
         return false;
      }
   }

   private static void invoke(Object target, Method method, Object value) {
      if (method != null) {
         try {
            method.invoke(target, value);
         } catch (Throwable var4) {
            LteLog.LOGGER.warn("[lte] psl: could not drive a fangsu door", var4);
         }

      }
   }
}
