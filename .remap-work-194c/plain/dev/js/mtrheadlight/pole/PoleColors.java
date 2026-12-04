package dev.js.mtrheadlight.pole;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import mtr.data.DataCache;
import mtr.data.RailwayData;
import mtr.data.Route;
import mtr.data.Station;
import mtr.data.Route.RoutePlatform;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class PoleColors {
   public static final int WHITE = -1;
   public static final int SCAN_RADIUS = 24;
   private static boolean loggedFailure;

   private PoleColors() {
   }

   public static int resolve(Level world, BlockPos pos) {
      if (world != null && pos != null) {
         try {
            if (world.isClientSide) {
               return PoleColorsClient.resolve(pos);
            } else {
               RailwayData data = RailwayData.getInstance(world);
               if (data != null && data.dataCache != null) {
                  Station station = findStation(data.dataCache, pos, data.stations);
                  if (station == null) {
                     return 0;
                  } else {
                     int stationRgb = station.color & 16777215;
                     return stationRgb != 0 ? stationRgb : routeColor(data.routes, data.dataCache, station);
                  }
               } else {
                  return 0;
               }
            }
         } catch (Throwable var5) {
            if (!loggedFailure) {
               loggedFailure = true;
               LteLog.LOGGER.warn("[lte] pole: could not resolve the station colour at {}", pos, var5);
            }

            return 0;
         }
      } else {
         return 0;
      }
   }

   public static int resolveLine(Level world, BlockPos pos) {
      if (world != null && pos != null) {
         try {
            if (world.isClientSide) {
               return PoleColorsClient.resolveLine(pos);
            } else {
               RailwayData data = RailwayData.getInstance(world);
               if (data != null && data.dataCache != null) {
                  Station station = findStation(data.dataCache, pos, data.stations);
                  return station == null ? 0 : routeColor(data.routes, data.dataCache, station);
               } else {
                  return 0;
               }
            }
         } catch (Throwable var4) {
            return 0;
         }
      } else {
         return 0;
      }
   }

   public static Station findStation(DataCache cache, BlockPos pos, Set<Station> stations) {
      if (cache != null && pos != null) {
         Station exact = (Station)cache.blockPosToStation.get(pos);
         if (exact != null) {
            return exact;
         } else {
            Station near = nearest(cache.blockPosToStation, pos);
            if (near != null) {
               return near;
            } else {
               try {
                  return RailwayData.getStation(stations, cache, pos);
               } catch (Throwable var6) {
                  return null;
               }
            }
         }
      } else {
         return null;
      }
   }

   private static Station nearest(Map<BlockPos, Station> map, BlockPos pos) {
      if (map != null && !map.isEmpty()) {
         Station best = null;
         double bestDistance = Double.MAX_VALUE;

         for(Entry<BlockPos, Station> entry : map.entrySet()) {
            BlockPos other = (BlockPos)entry.getKey();
            Station station = (Station)entry.getValue();
            if (other != null && station != null && Math.abs(other.getX() - pos.getX()) <= 24 && Math.abs(other.getY() - pos.getY()) <= 24 && Math.abs(other.getZ() - pos.getZ()) <= 24) {
               double distance = other.distSqr(pos);
               if (distance < bestDistance) {
                  bestDistance = distance;
                  best = station;
               }
            }
         }

         return best;
      } else {
         return null;
      }
   }

   public static int routeColor(Collection<Route> routes, DataCache cache, Station station) {
      if (routes != null && !routes.isEmpty() && station != null) {
         List<Route> sorted = new ArrayList(routes);
         sorted.sort(Comparator.comparingLong((routex) -> routex == null ? Long.MAX_VALUE : routex.id));

         for(Route route : sorted) {
            if (route != null) {
               int rgb = route.color & 16777215;
               if (rgb != 0 && servesStation(cache, route, station)) {
                  return rgb;
               }
            }
         }

         return 0;
      } else {
         return 0;
      }
   }

   private static boolean servesStation(DataCache cache, Route route, Station station) {
      if (route.platformIds != null && !route.platformIds.isEmpty() && cache != null) {
         for(RoutePlatform platform : route.platformIds) {
            if (platform != null) {
               Station owner = (Station)cache.platformIdToStation.get(platform.platformId);
               if (owner != null && owner.id == station.id) {
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }
}
