package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import mtr.data.AreaBase;
import mtr.data.DataCache;
import mtr.data.Platform;
import mtr.data.RailwayData;
import mtr.data.Station;
import mtr.path.PathData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

public final class XiamenEsbStations {
   public static final int CLOSE_RADIUS = 8;
   public static final int CLOSE_VERTICAL = 6;
   public static final int CLOSE_HORIZONTAL = 6;

   private XiamenEsbStations() {
   }

   @Nullable
   public static XiamenEsbStations.Resolved resolve(ServerLevel world, BlockPos pos) {
      RailwayData data;
      try {
         data = RailwayData.getInstance(world);
      } catch (Throwable var11) {
         LteLog.LOGGER.warn("[lte] esb: RailwayData unavailable", var11);
         return null;
      }

      if (data != null && data.platforms != null) {
         DataCache cache = data.dataCache;
         long found = 0L;

         try {
            found = RailwayData.getClosePlatformId(data.platforms, cache, pos, 8, 6, 6);
         } catch (Throwable var10) {
            found = 0L;
         }

         if (found == 0L) {
            try {
               Platform exact = RailwayData.getPlatformByPos(data.platforms, pos);
               if (exact != null) {
                  found = exact.id;
               }
            } catch (Throwable var9) {
               found = 0L;
            }
         }

         if (found == 0L) {
            return null;
         } else {
            Platform platform = findPlatform(data, found);
            if (platform == null) {
               return null;
            } else {
               Set<Long> platformIds = new LinkedHashSet();
               platformIds.add(platform.id);
               Set<UUID> platformRails = platformRails(data, platformIds);
               if (platformRails.isEmpty()) {
               }

               return new XiamenEsbStations.Resolved(ownerStation(data, cache, platform), platform, platformIds, platformRails);
            }
         }
      } else {
         return null;
      }
   }

   @Nullable
   private static Platform findPlatform(RailwayData data, long platformId) {
      if (data.platforms == null) {
         return null;
      } else {
         for(Platform platform : data.platforms) {
            if (platform != null && platform.id == platformId) {
               return platform;
            }
         }

         return null;
      }
   }

   @Nullable
   private static Station ownerStation(RailwayData data, @Nullable DataCache cache, Platform platform) {
      try {
         if (cache != null && cache.platformIdToStation != null) {
            Station owner = (Station)cache.platformIdToStation.get(platform.id);
            if (owner != null) {
               return owner;
            }
         }
      } catch (Throwable var6) {
      }

      try {
         if (data.stations == null) {
            return null;
         }

         BlockPos mid = platform.getMidPos();
         if (mid == null) {
            return null;
         }

         for(Station station : data.stations) {
            if (station != null && AreaBase.nonNullCorners(station) && station.inArea(mid.getX(), mid.getZ())) {
               return station;
            }
         }
      } catch (Throwable var7) {
      }

      return null;
   }

   private static Set<UUID> platformRails(RailwayData data, Set<Long> platformIds) {
      Set<UUID> rails = new HashSet();
      if (!platformIds.isEmpty() && data.platforms != null) {
         Iterator var3 = data.platforms.iterator();

         while(true) {
            List<BlockPos> positions;
            while(true) {
               if (!var3.hasNext()) {
                  return rails;
               }

               Platform platform = (Platform)var3.next();
               if (platform != null && platformIds.contains(platform.id)) {
                  try {
                     positions = platform.getOrderedPositions(platform.getMidPos(), true);
                     break;
                  } catch (Throwable var9) {
                  }
               }
            }

            if (positions != null && positions.size() >= 2) {
               for(int i = 0; i + 1 < positions.size(); ++i) {
                  BlockPos a = (BlockPos)positions.get(i);
                  BlockPos b = (BlockPos)positions.get(i + 1);
                  if (a != null && b != null && !a.equals(b)) {
                     rails.add(PathData.getRailProduct(a, b));
                  }
               }
            }
         }
      } else {
         return rails;
      }
   }

   public static boolean onPlatform(PathData segment, Set<Long> platformIds, Set<UUID> platformRails) {
      if (segment == null) {
         return false;
      } else if (platformIds.contains(segment.savedRailBaseId)) {
         return true;
      } else if (platformRails.isEmpty()) {
         return false;
      } else {
         try {
            UUID product = segment.getRailProduct();
            return product != null && platformRails.contains(product);
         } catch (Throwable var4) {
            return false;
         }
      }
   }

   public static List<BlockPos> platformPositions(RailwayData data, Set<Long> platformIds) {
      List<BlockPos> positions = new ArrayList();
      if (data != null && data.platforms != null) {
         for(Platform platform : data.platforms) {
            if (platform != null && platformIds.contains(platform.id)) {
               BlockPos mid = platform.getMidPos();
               if (mid != null) {
                  positions.add(mid);
               }
            }
         }

         return positions;
      } else {
         return positions;
      }
   }

   public static record Resolved(@Nullable Station station, Platform platform, Set<Long> platformIds, Set<UUID> platformRails) {
      public long platformId() {
         return this.platform.id;
      }

      public String name() {
         if (this.station != null && this.station.name != null && !this.station.name.isBlank()) {
            return this.station.name;
         } else {
            String platform = this.platformName();
            return platform.isEmpty() ? "\u672a\u547d\u540d\u8f66\u7ad9" : platform;
         }
      }

      public String platformName() {
         return this.platform.name != null && !this.platform.name.isBlank() ? this.platform.name : "";
      }
   }
}
