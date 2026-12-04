package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mtr.block.BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PslDoors {
   private static final Map<String, PslDoors.Cache> CACHE = new HashMap();
   private static final long CACHE_TICKS = 600L;
   private static final PslDoors.Cache EMPTY = new PslDoors.Cache(List.of(), List.of(), 0L);

   private PslDoors() {
   }

   private static PslDoors.Cache cacheOf(ServerLevel world, long platformId) {
      String key = String.valueOf(world.dimension().location()) + "#" + platformId;
      PslDoors.Cache cached = (PslDoors.Cache)CACHE.get(key);
      long now = world.getGameTime();
      if (cached != null && now - cached.tick < 600L) {
         return cached;
      } else {
         try {
            RailwayData data = RailwayData.getInstance(world);
            if (data == null) {
               return EMPTY;
            } else {
               Platform platform = null;

               for(Platform candidate : data.platforms) {
                  if (candidate.id == platformId) {
                     platform = candidate;
                     break;
                  }
               }

               if (platform == null) {
                  return EMPTY;
               } else {
                  BlockPos mid = platform.getMidPos();
                  List<BlockPos> ordered = platform.getOrderedPositions(mid, true);
                  int minX = mid.getX();
                  int maxX = mid.getX();
                  int minY = mid.getY();
                  int maxY = mid.getY();
                  int minZ = mid.getZ();
                  int maxZ = mid.getZ();

                  for(BlockPos pos : ordered) {
                     minX = Math.min(minX, pos.getX());
                     maxX = Math.max(maxX, pos.getX());
                     minY = Math.min(minY, pos.getY());
                     maxY = Math.max(maxY, pos.getY());
                     minZ = Math.min(minZ, pos.getZ());
                     maxZ = Math.max(maxZ, pos.getZ());
                  }

                  List<BlockPos> doors = new ArrayList();
                  List<BlockPos> thirdParty = new ArrayList();

                  for(int x = minX - 4; x <= maxX + 4; ++x) {
                     for(int z = minZ - 4; z <= maxZ + 4; ++z) {
                        for(int y = minY; y <= maxY + 4; ++y) {
                           BlockPos pos = new BlockPos(x, y, z);
                           BlockEntity candidate = world.getBlockEntity(pos);
                           if (candidate instanceof TileEntityPSDAPGDoorBase) {
                              doors.add(pos);
                           } else if (PslAdapters.isFangsuDoor(candidate) || PslAdapters.isMetropolisDoor(world, pos)) {
                              doors.add(pos);
                              thirdParty.add(pos);
                           }
                        }
                     }
                  }

                  PslDoors.Cache result = new PslDoors.Cache(doors, thirdParty, now);
                  CACHE.put(key, result);
                  return result;
               }
            }
         } catch (Throwable var24) {
            LteLog.LOGGER.warn("[lte] psl: could not collect the platform doors", var24);
            return EMPTY;
         }
      }
   }

   public static int applyIsolation(Level world, long platformId, boolean open, boolean notify) {
      if (world instanceof ServerLevel) {
         ServerLevel serverWorld = (ServerLevel)world;
         if (platformId != 0L) {
            PslDoors.Cache cache = cacheOf(serverWorld, platformId);
            List<BlockPos> doors = cache.doors();

            for(BlockPos pos : doors) {
               PslDoorOverride.put(serverWorld, pos, open);
            }

            for(BlockPos pos : cache.thirdParty()) {
               PslAdapters.apply(serverWorld, pos, open);
               PslAdapters.applyMetropolis(serverWorld, pos, open);
            }

            if (notify && !doors.isEmpty()) {
               PslNet.sendDoors(serverWorld, doors, open);
            }

            return doors.size();
         }
      }

      return 0;
   }

   public static void clearIsolation(Level world, long platformId) {
      if (world instanceof ServerLevel) {
         ServerLevel serverWorld = (ServerLevel)world;
         if (platformId != 0L) {
            PslDoors.Cache cache = cacheOf(serverWorld, platformId);
            List<BlockPos> doors = cache.doors();

            for(BlockPos pos : doors) {
               PslDoorOverride.remove(serverWorld, pos);
               PslAdapters.release(serverWorld, pos);
               PslAdapters.releaseMetropolis(pos);
            }

            PslNet.sendDoors(serverWorld, doors, (Boolean)null);
            return;
         }
      }

   }

   public static void clearCache() {
      CACHE.clear();
   }

   public static boolean isDoor(Level world, BlockPos pos) {
      BlockEntity entity = world.getBlockEntity(pos);
      return entity instanceof TileEntityPSDAPGDoorBase;
   }

   private static record Cache(List<BlockPos> doors, List<BlockPos> thirdParty, long tick) {
   }
}
