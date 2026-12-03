package dev.js.mtrheadlight.xiamen.sz;

import dev.js.mtrheadlight.xiamen.XiamenRouteStyle;
import dev.js.mtrheadlight.xiamen.XiamenStripPainter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.data.Route;
import mtr.data.Station;
import mtr.data.Route.CircularState;

final class ShenzhenRouteData {
   final String[] names;
   final String[] namesEn;
   final int currentIndex;
   final int lineRgb;
   final XiamenStripPainter.Interchange[] interchanges;
   final String terminalCjk;
   final String terminalEn;
   final String lineNumber;
   final String currentCjk;
   final String currentEn;
   final String prevCjk;
   final String prevEn;
   final String nextCjk;
   final String nextEn;

   private ShenzhenRouteData(String[] names, String[] namesEn, int currentIndex, int lineRgb, XiamenStripPainter.Interchange[] interchanges, String terminalCjk, String terminalEn, String lineNumber, String currentCjk, String currentEn, String prevCjk, String prevEn, String nextCjk, String nextEn) {
      this.names = names;
      this.namesEn = namesEn;
      this.currentIndex = currentIndex;
      this.lineRgb = lineRgb;
      this.interchanges = interchanges;
      this.terminalCjk = terminalCjk;
      this.terminalEn = terminalEn;
      this.lineNumber = lineNumber;
      this.currentCjk = currentCjk;
      this.currentEn = currentEn;
      this.prevCjk = prevCjk;
      this.prevEn = prevEn;
      this.nextCjk = nextCjk;
      this.nextEn = nextEn;
   }

   boolean hasRoute() {
      return this.names != null && this.names.length >= 2;
   }

   static ShenzhenRouteData load(long platformId) {
      if (platformId == 0L) {
         return null;
      } else {
         List<ClientCache.PlatformRouteDetails> all = ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
         if (all != null && !all.isEmpty()) {
            ClientCache.PlatformRouteDetails primary = primaryDetails(all);
            if (primary == null) {
               return null;
            } else {
               List<ClientCache.PlatformRouteDetails.StationDetails> stations = primary.stationDetails;
               if (stations != null && stations.size() >= 2) {
                  int count = stations.size();
                  String[] names = new String[count];
                  String[] namesEn = new String[count];

                  for(int i = 0; i < count; ++i) {
                     ClientCache.PlatformRouteDetails.StationDetails station = (ClientCache.PlatformRouteDetails.StationDetails)stations.get(i);
                     String raw = station != null && station.stationName != null ? station.stationName : "";
                     names[i] = XiamenStripPainter.cjkPart(raw);
                     namesEn[i] = XiamenStripPainter.enPart(raw);
                  }

                  Route route = XiamenRouteStyle.findRoute(platformId, primary.routeName);
                  int lineRgb = XiamenRouteStyle.lineColor(route, primary.routeName);
                  XiamenStripPainter.Interchange[] swaps = interchanges(all, stations, primary.routeName, route);
                  StringBuilder cjk = new StringBuilder();
                  StringBuilder en = new StringBuilder();

                  for(ClientCache.PlatformRouteDetails details : all) {
                     if (details != null && details.stationDetails != null && !details.stationDetails.isEmpty()) {
                        int index = clamp(details.currentStationIndex, details.stationDetails.size());
                        ClientCache.PlatformRouteDetails.StationDetails station = (ClientCache.PlatformRouteDetails.StationDetails)details.stationDetails.get(index);
                        String raw = station != null && station.stationName != null ? station.stationName : "";
                        String one = XiamenStripPainter.cjkPart(raw);
                        String oneEn = XiamenStripPainter.enPart(raw);
                        if (!one.isEmpty() && cjk.indexOf(one) < 0) {
                           if (cjk.length() > 0) {
                              cjk.append('\uff0f');
                           }

                           cjk.append(one);
                        }

                        if (!oneEn.isEmpty() && en.indexOf(oneEn) < 0) {
                           if (en.length() > 0) {
                              en.append(" / ");
                           }

                           en.append(oneEn);
                        }
                     }
                  }

                  int index = clamp(primary.currentStationIndex, count);
                  String prevCjk = "";
                  String prevEn = "";
                  String nextCjk = "";
                  String nextEn = "";
                  if (index - 1 >= 0) {
                     ClientCache.PlatformRouteDetails.StationDetails station = (ClientCache.PlatformRouteDetails.StationDetails)stations.get(index - 1);
                     String raw = station != null && station.stationName != null ? station.stationName : "";
                     prevCjk = XiamenStripPainter.cjkPart(raw);
                     prevEn = XiamenStripPainter.enPart(raw);
                  }

                  if (index + 1 < count) {
                     ClientCache.PlatformRouteDetails.StationDetails station = (ClientCache.PlatformRouteDetails.StationDetails)stations.get(index + 1);
                     String raw = station != null && station.stationName != null ? station.stationName : "";
                     nextCjk = XiamenStripPainter.cjkPart(raw);
                     nextEn = XiamenStripPainter.enPart(raw);
                  }

                  return new ShenzhenRouteData(names, namesEn, primary.currentStationIndex, lineRgb, swaps, names[count - 1], namesEn[count - 1], XiamenRouteStyle.lineNumber(route, primary.routeName), cjk.toString(), en.toString(), prevCjk, prevEn, nextCjk, nextEn);
               } else {
                  return null;
               }
            }
         } else {
            return null;
         }
      }
   }

   private static int clamp(int index, int size) {
      return Math.max(0, Math.min(size - 1, index));
   }

   private static ClientCache.PlatformRouteDetails primaryDetails(List<ClientCache.PlatformRouteDetails> all) {
      for(ClientCache.PlatformRouteDetails details : all) {
         if (details != null && details.circularState == CircularState.NONE && details.stationDetails != null && details.stationDetails.size() >= 2) {
            return details;
         }
      }

      return null;
   }

   private static XiamenStripPainter.Interchange[] interchanges(List<ClientCache.PlatformRouteDetails> allDetails, List<ClientCache.PlatformRouteDetails.StationDetails> stations, String routeName, Route route) {
      Set<Integer> ownColors = new HashSet();
      Set<String> ownNames = new HashSet();
      if (allDetails != null) {
         for(ClientCache.PlatformRouteDetails details : allDetails) {
            if (details != null) {
               ownColors.add(details.routeColor & 16777215);
               ownNames.add(XiamenRouteStyle.shortName(details.routeName));
            }
         }
      }

      ownColors.add(XiamenRouteStyle.lineColor(route, routeName) & 16777215);
      ownNames.add(XiamenRouteStyle.shortName(routeName));
      List<XiamenStripPainter.Interchange> found = new ArrayList();

      for(int i = 0; i < stations.size(); ++i) {
         ClientCache.PlatformRouteDetails.StationDetails station = (ClientCache.PlatformRouteDetails.StationDetails)stations.get(i);
         List<ClientCache.ColorNameTuple> tuples = stationInterchangeTuples(route, i, station == null ? null : station.stationName, ownColors, ownNames);
         if (tuples.isEmpty() && station != null) {
            tuples = foreignTuples(station.interchangeRoutes, ownColors, ownNames);
         }

         for(ClientCache.ColorNameTuple tuple : tuples) {
            Route swapRoute = XiamenRouteStyle.findRouteByName(tuple.name);
            int rgb;
            if ((tuple.color & 16777215) != 0) {
               rgb = tuple.color & 16777215;
            } else {
               rgb = XiamenRouteStyle.lineColor(swapRoute, tuple.name);
            }

            found.add(XiamenStripPainter.Interchange.ofLine(i, rgb, XiamenRouteStyle.lineNumber(swapRoute, tuple.name), tuple.name));
         }
      }

      return found.isEmpty() ? null : (XiamenStripPainter.Interchange[])found.toArray(new XiamenStripPainter.Interchange[0]);
   }

   private static List<ClientCache.ColorNameTuple> stationInterchangeTuples(Route route, int index, String expectedStationName, Set<Integer> ownColors, Set<String> ownNames) {
      if (route != null && route.platformIds != null && index >= 0 && index < route.platformIds.size()) {
         long platformId = ((Route.RoutePlatform)route.platformIds.get(index)).platformId;
         Station station = (Station)ClientData.DATA_CACHE.platformIdToStation.get(platformId);
         if (station == null) {
            return Collections.emptyList();
         } else if (expectedStationName != null && !expectedStationName.isEmpty() && !XiamenStripPainter.cjkPart(expectedStationName).equals(XiamenStripPainter.cjkPart(station.name))) {
            return Collections.emptyList();
         } else {
            Map<Integer, ClientCache.ColorNameTuple> all = (Map)ClientData.DATA_CACHE.stationIdToRoutes.get(station.id);
            return all == null ? Collections.emptyList() : foreignTuples(all.values(), ownColors, ownNames);
         }
      } else {
         return Collections.emptyList();
      }
   }

   private static List<ClientCache.ColorNameTuple> foreignTuples(Collection<ClientCache.ColorNameTuple> tuples, Set<Integer> ownColors, Set<String> ownNames) {
      if (tuples != null && !tuples.isEmpty()) {
         List<ClientCache.ColorNameTuple> found = new ArrayList();

         for(ClientCache.ColorNameTuple tuple : tuples) {
            if (tuple != null && tuple.name != null && !tuple.name.isEmpty() && !ownColors.contains(tuple.color & 16777215) && !ownNames.contains(XiamenRouteStyle.shortName(tuple.name))) {
               boolean dup = false;

               for(ClientCache.ColorNameTuple kept : found) {
                  if ((kept.color & 16777215) == (tuple.color & 16777215) && XiamenRouteStyle.shortName(kept.name).equals(XiamenRouteStyle.shortName(tuple.name))) {
                     dup = true;
                     break;
                  }
               }

               if (!dup) {
                  found.add(tuple);
               }
            }
         }

         found.sort((a, b) -> Integer.compare(a.color & 16777215, b.color & 16777215));
         return found;
      } else {
         return Collections.emptyList();
      }
   }
}
