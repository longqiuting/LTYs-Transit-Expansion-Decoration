package dev.js.mtrheadlight.xiamen.psl;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public final class PslRegistry {
   private static final Map<ResourceKey<Level>, Map<Long, Set<BlockPos>>> BY_PLATFORM = new ConcurrentHashMap();

   private PslRegistry() {
   }

   public static void register(Level world, long platformId, BlockPos pos) {
      if (world != null && platformId != 0L) {
         ((Set)((Map)BY_PLATFORM.computeIfAbsent(world.dimension(), (k) -> new ConcurrentHashMap())).computeIfAbsent(platformId, (k) -> ConcurrentHashMap.newKeySet())).add(pos.immutable());
      }
   }

   public static void unregister(Level world, BlockPos pos) {
      if (world != null) {
         Map<Long, Set<BlockPos>> map = (Map)BY_PLATFORM.get(world.dimension());
         if (map != null) {
            for(Set<BlockPos> set : map.values()) {
               set.remove(pos);
            }

         }
      }
   }

   public static Set<BlockPos> peers(Level world, long platformId, BlockPos except) {
      if (world != null && platformId != 0L) {
         Map<Long, Set<BlockPos>> map = (Map)BY_PLATFORM.get(world.dimension());
         if (map == null) {
            return Set.of();
         } else {
            Set<BlockPos> set = (Set)map.get(platformId);
            if (set == null) {
               return Set.of();
            } else {
               Set<BlockPos> result = ConcurrentHashMap.newKeySet();

               for(BlockPos pos : set) {
                  if (!pos.equals(except)) {
                     result.add(pos);
                  }
               }

               return result;
            }
         }
      } else {
         return Set.of();
      }
   }

   public static void clear() {
      BY_PLATFORM.clear();
   }
}
