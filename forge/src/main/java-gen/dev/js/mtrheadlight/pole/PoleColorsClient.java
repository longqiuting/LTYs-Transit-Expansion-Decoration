package dev.js.mtrheadlight.pole;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.client.ClientCache.ColorNameTuple;
import mtr.data.Station;
import net.minecraft.core.BlockPos;

final class PoleColorsClient {
   private PoleColorsClient() {
   }

   static int resolveLine(BlockPos pos) {
      if (pos == null) {
         return 0;
      } else {
         ClientCache cache = ClientData.DATA_CACHE;
         if (cache == null) {
            return 0;
         } else {
            Station station = PoleColors.findStation(cache, pos, ClientData.STATIONS);
            if (station == null) {
               return 0;
            } else {
               Map<Integer, ColorNameTuple> all = (Map)cache.stationIdToRoutes.get(station.id);
               if (all != null && !all.isEmpty()) {
                  List<Integer> colours = new ArrayList(all.keySet());
                  colours.sort(Integer::compareTo);

                  for(Integer colour : colours) {
                     if (colour != null && (colour & 16777215) != 0) {
                        return colour & 16777215;
                     }
                  }

                  return 0;
               } else {
                  return 0;
               }
            }
         }
      }
   }

   static int resolve(BlockPos pos) {
      if (pos == null) {
         return 0;
      } else {
         ClientCache cache = ClientData.DATA_CACHE;
         if (cache == null) {
            return 0;
         } else {
            Station station = PoleColors.findStation(cache, pos, ClientData.STATIONS);
            if (station == null) {
               return 0;
            } else {
               int stationRgb = station.color & 16777215;
               if (stationRgb != 0) {
                  return stationRgb;
               } else {
                  Map<Integer, ColorNameTuple> all = (Map)cache.stationIdToRoutes.get(station.id);
                  if (all != null && !all.isEmpty()) {
                     List<Integer> colours = new ArrayList(all.keySet());
                     colours.sort(Integer::compareTo);

                     for(Integer colour : colours) {
                        if (colour != null && (colour & 16777215) != 0) {
                           return colour & 16777215;
                        }
                     }

                     return 0;
                  } else {
                     return 0;
                  }
               }
            }
         }
      }
   }
}
