package dev.js.mtrheadlight.xiamen.psl;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class PslDoorOverride {
   private static final Map<ResourceKey<Level>, Map<Long, Boolean>> OVERRIDES = new ConcurrentHashMap();
   private static final ThreadLocal<Boolean> BYPASS = ThreadLocal.withInitial(() -> Boolean.FALSE);
   private static final Map<Long, float[]> ANIM = new HashMap();
   private static final float MOVE_TICKS = 14.0F;

   private PslDoorOverride() {
   }

   private static Map<Long, Boolean> map(ResourceKey<Level> key) {
      return (Map)OVERRIDES.computeIfAbsent(key, (k) -> new ConcurrentHashMap());
   }

   public static void put(Level world, BlockPos pos, boolean open) {
      if (world != null) {
         map(world.dimension()).put(pos.asLong(), open);
      }
   }

   public static void remove(Level world, BlockPos pos) {
      if (world != null) {
         Map<Long, Boolean> m = (Map<Long, Boolean>)(Map)OVERRIDES.get(world.dimension());
         if (m != null) {
            m.remove(pos.asLong());
         }

         ANIM.remove(pos.asLong());
      }
   }

   public static Boolean get(Level world, BlockPos pos) {
      if (world == null) {
         return null;
      } else {
         Map<Long, Boolean> m = (Map<Long, Boolean>)(Map)OVERRIDES.get(world.dimension());
         return m == null ? null : (Boolean)m.get(pos.asLong());
      }
   }

   public static void clearOverrides(Level world) {
      if (world != null) {
         Map<Long, Boolean> m = (Map<Long, Boolean>)(Map)OVERRIDES.get(world.dimension());
         if (m != null) {
            m.clear();
         }
      }

   }

   public static void clear(Level world) {
      clearOverrides(world);
      ANIM.clear();
   }

   public static void clearAll() {
      OVERRIDES.clear();
      ANIM.clear();
   }

   public static Map<Long, Boolean> entries(Level world) {
      if (world == null) {
         return Map.of();
      } else {
         Map<Long, Boolean> m = (Map<Long, Boolean>)(Map)OVERRIDES.get(world.dimension());
         return (Map<Long, Boolean>)(m == null ? Map.of() : new HashMap<Long, Boolean>(m));
      }
   }

   public static boolean bypass() {
      return BYPASS.get();
   }

   public static void runBypassed(Runnable action) {
      BYPASS.set(Boolean.TRUE);

      try {
         action.run();
      } finally {
         BYPASS.set(Boolean.FALSE);
      }

   }

   public static boolean isIsolated(Level world, BlockPos pos) {
      return get(world, pos) != null;
   }

   public static float progress(Level world, BlockPos pos, boolean open, float tickDelta, float currentProgress) {
      long key = pos.asLong();
      float target = open ? 0.97F : 0.0F;
      float now = (float)world.getGameTime() + tickDelta;
      float[] anim = (float[])ANIM.get(key);
      if (anim == null) {
         anim = new float[]{now, currentProgress, target};
         ANIM.put(key, anim);
      } else if (Math.abs(anim[2] - target) > 1.0E-4F) {
         float t = Math.min(1.0F, Math.max(0.0F, (now - anim[0]) / 14.0F));
         float current = anim[1] + (anim[2] - anim[1]) * t;
         anim[0] = now;
         anim[1] = current;
         anim[2] = target;
      }

      float t = Math.min(1.0F, Math.max(0.0F, (now - anim[0]) / 14.0F));
      return anim[1] + (anim[2] - anim[1]) * t;
   }
}
