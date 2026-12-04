package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import mtr.client.ClientData;
import mtr.data.RailwayData;
import mtr.data.Route;
import mtr.data.ScheduleEntry;
import mtr.data.Station;
import mtr.data.TrainClient;
import mtr.data.Route.RoutePlatform;
import mtr.path.PathData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class DestinationColors {
   private static final int SEARCH_RADIUS = 12;
   private static final int SEARCH_HORIZONTAL = 6;
   private static final int SEARCH_VERTICAL = 6;
   private static final long WINDOW_BEFORE_MS = 20000L;
   private static final long WINDOW_AFTER_MS = 180000L;
   private static final long DOOR_CLOSE_HOLD_MS = 10000L;
   private static final long PARKED_HOLD_MS = 1000L;
   private static final long SCHEDULE_HOLD_MS = 3000L;
   private static final long TTL_MS = 400L;
   private static final int LIMIT = 1024;
   private static final boolean DEBUG = Boolean.getBoolean("lte.debug.destlight");
   private static final Map<Long, Long> DEBUG_AT = new HashMap();
   private static final Map<Long, DestinationColors.Stamp> CACHE = new HashMap();
   private static final Map<String, DestinationColors.DoorState> DOORS = new HashMap();
   private static final Map<Long, DestinationColors.Lock> LOCKS = new HashMap();

   private DestinationColors() {
   }

   public static int colorAt(Level world, BlockPos pos) {
      long key = pos.asLong();
      long now = System.currentTimeMillis();
      DestinationColors.Stamp cached = (DestinationColors.Stamp)CACHE.get(key);
      if (cached != null && now - cached.at < 400L) {
         return cached.rgb;
      } else {
         int rgb = 0;

         try {
            rgb = resolve(pos, now);
         } catch (Throwable var9) {
            LteLog.LOGGER.debug("[lte] destination light: colour lookup failed", var9);
         }

         if (CACHE.size() > 1024) {
            CACHE.clear();
         }

         CACHE.put(key, new DestinationColors.Stamp(rgb, now));
         return rgb;
      }
   }

   public static void clear() {
      CACHE.clear();
      DOORS.clear();
      LOCKS.clear();
   }

   private static int resolve(BlockPos pos, long now) {
      long platformId;
      try {
         platformId = RailwayData.getClosePlatformId(ClientData.PLATFORMS, ClientData.DATA_CACHE, pos, 12, 6, 6);
      } catch (Throwable var11) {
         return 0;
      }

      if (platformId == 0L) {
         debug(pos, "no platform near");
         return 0;
      } else {
         DestinationColors.Lock lock = (DestinationColors.Lock)LOCKS.computeIfAbsent(platformId, (id) -> new DestinationColors.Lock());
         ScheduleEntry entry = nextEntry(platformId, now);
         if (entry != null) {
            int scheduled = colorOfEntry(entry, platformId);
            if (scheduled != 0) {
               lock.rgb = scheduled;
            }
         }

         TrainClient stopping = trainStoppingAt(platformId);
         if (stopping != null) {
            if (lock.rgb == 0) {
               int fromTrain = terminusColorOf(stopping);
               if (fromTrain != 0) {
                  lock.rgb = fromTrain;
               }
            }

            boolean justClosed = doorJustClosed(stopping, now);
            long closedAt = closedAt(stopping);
            if (!stopping.isDoorOpening() && !justClosed) {
               if (closedAt != 0L) {
                  lock.until = Math.max(lock.until, closedAt + 10000L);
               } else {
                  lock.until = Math.max(lock.until, now + 1000L);
               }
            } else {
               lock.until = now + 10000L;
            }
         } else if (entry != null) {
            lock.until = Math.max(lock.until, now + 3000L);
         }

         if (lock.until > now && lock.rgb != 0) {
            debug(pos, "platform " + platformId + " on " + hex(lock.rgb) + (stopping != null ? " (train)" : " (schedule)"));
            return lock.rgb;
         } else {
            debug(pos, "platform " + platformId + " off");
            return 0;
         }
      }
   }

   private static ScheduleEntry nextEntry(long platformId, long now) {
      Set<ScheduleEntry> entries = (Set)ClientData.SCHEDULES_FOR_PLATFORM.get(platformId);
      if (entries != null && !entries.isEmpty()) {
         ScheduleEntry upcoming = null;
         long upcomingDelta = Long.MAX_VALUE;
         ScheduleEntry recent = null;
         long recentDelta = Long.MAX_VALUE;

         for(ScheduleEntry entry : entries) {
            long delta = entry.arrivalMillis - now;
            if (delta >= 0L) {
               if (delta <= 20000L && delta < upcomingDelta) {
                  upcomingDelta = delta;
                  upcoming = entry;
               }
            } else if (-delta <= 180000L && -delta < recentDelta) {
               recentDelta = -delta;
               recent = entry;
            }
         }

         return upcoming != null ? upcoming : recent;
      } else {
         return null;
      }
   }

   private static int colorOfEntry(ScheduleEntry entry, long platformId) {
      Route route = routeById(entry.routeId);
      if (route == null) {
         return 0;
      } else {
         int hereIndex = route.getPlatformIdIndex(platformId);
         if (hereIndex >= 0 && !route.platformIds.isEmpty()) {
            boolean forward = entry.currentStationIndex <= hereIndex;
            long terminusId = forward ? ((RoutePlatform)route.platformIds.get(route.platformIds.size() - 1)).platformId : ((RoutePlatform)route.platformIds.get(0)).platformId;
            Station terminus = (Station)ClientData.DATA_CACHE.platformIdToStation.get(terminusId);
            return terminus == null ? 0 : terminus.color & 16777215;
         } else {
            return 0;
         }
      }
   }

   private static Route routeById(long routeId) {
      for(Route route : ClientData.ROUTES) {
         if (route.id == routeId) {
            return route;
         }
      }

      return null;
   }

   private static TrainClient trainStoppingAt(long platformId) {
      for(TrainClient train : ClientData.TRAINS) {
         if (train != null && !train.isRemoved && train.path != null && !train.path.isEmpty()) {
            int index = Math.max(0, Math.min(train.path.size() - 1, train.getCurrentStationIndex()));
            PathData stop = (PathData)train.path.get(index);
            if (stop != null && stop.savedRailBaseId == platformId && (train.isDoorOpening() || closedAt(train) != 0L)) {
               return train;
            }
         }
      }

      return null;
   }

   private static int terminusColorOf(TrainClient train) {
      if (train.path == null) {
         return 0;
      } else {
         for(int i = train.path.size() - 1; i >= 0; --i) {
            PathData stop = (PathData)train.path.get(i);
            if (stop != null && stop.dwellTime > 0 && stop.savedRailBaseId != 0L) {
               Station station = (Station)ClientData.DATA_CACHE.platformIdToStation.get(stop.savedRailBaseId);
               if (station != null && station.color != 0) {
                  return station.color & 16777215;
               }
            }
         }

         return 0;
      }
   }

   private static boolean doorJustClosed(TrainClient train, long now) {
      DestinationColors.DoorState state = (DestinationColors.DoorState)DOORS.computeIfAbsent(train.trainId, (id) -> new DestinationColors.DoorState());
      boolean open = train.isDoorOpening();
      boolean justClosed = state.open && !open;
      if (justClosed) {
         state.closedAt = now;
      }

      if (open) {
         state.closedAt = 0L;
      }

      state.open = open;
      if (DOORS.size() > 512) {
         DOORS.clear();
      }

      return justClosed;
   }

   private static long closedAt(TrainClient train) {
      DestinationColors.DoorState state = (DestinationColors.DoorState)DOORS.get(train.trainId);
      return state == null ? 0L : state.closedAt;
   }

   private static String hex(int rgb) {
      return rgb == 0 ? "off" : String.format("#%06X", rgb);
   }

   private static void debug(BlockPos pos, String message) {
      if (DEBUG) {
         long now = System.currentTimeMillis();
         long last = DEBUG_AT.getOrDefault(pos.asLong(), 0L);
         if (now - last >= 5000L) {
            DEBUG_AT.put(pos.asLong(), now);
            LteLog.LOGGER.info("[lte] destlight @{}: {}", pos, message);
         }
      }
   }

   private static final class DoorState {
      private boolean open;
      private long closedAt;
   }

   private static final class Lock {
      private long until;
      private int rgb;
   }

   private static record Stamp(int rgb, long at) {
   }
}
