package dev.js.mtrheadlight.xiamen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.NativeImage.Format;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.decor.DecorConfig;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mtr.client.ClientData;
import mtr.client.ClientCache.ColorNameTuple;
import mtr.client.ClientCache.PlatformRouteDetails;
import mtr.client.ClientCache.PlatformRouteDetails.StationDetails;
import mtr.data.Route;
import mtr.data.Station;
import mtr.data.Route.CircularState;
import mtr.data.Route.RoutePlatform;

public final class XiamenRouteStrip {
   private XiamenRouteStrip() {
   }

   public static NativeImage paint(long platformId, boolean vertical, boolean flip, float aspectRatio, boolean transparentWhite) {
      try {
         if (!XiamenRouteScope.active()) {
            return null;
         } else {
            DecorConfig cfg = DecorConfig.get();
            if (cfg != null && cfg.xiamenRouteStrip) {
               if (!vertical && aspectRatio > 0.05F) {
                  List<PlatformRouteDetails> all = ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
                  PlatformRouteDetails details = primaryDetails(all);
                  if (details == null) {
                     return null;
                  } else {
                     List<StationDetails> stations = details.stationDetails;
                     int count = stations == null ? 0 : stations.size();
                     if (count < 2) {
                        return null;
                     } else {
                        Route route = XiamenRouteStyle.findRoute(platformId, details.routeName);
                        int lineRgb = XiamenRouteStyle.lineColor(cfg, route, details.routeName);
                        XiamenStripPainter.Model model = new XiamenStripPainter.Model();
                        model.names = new String[count];
                        model.namesEn = new String[count];

                        for(int i = 0; i < count; ++i) {
                           StationDetails station = (StationDetails)stations.get(i);
                           String raw = station == null ? "" : station.stationName;
                           model.names[i] = XiamenStripPainter.cjkPart(raw);
                           model.namesEn[i] = XiamenStripPainter.enPart(raw);
                        }

                        model.currentIndex = details.currentStationIndex;
                        model.lineRgb = lineRgb;
                        model.lineNumber = XiamenRouteStyle.lineNumber(route, details.routeName);
                        int direction = XiamenRouteScope.arrowDirection();
                        model.direction = direction != 0 ? direction : (flip ? 2 : 0);
                        model.namesBelow = cfg.routeStripNamesBelow;
                        model.aspectRatio = aspectRatio;
                        model.transparent = transparentWhite;
                        model.interchanges = interchanges(cfg, all, stations, details.routeName, route);
                        BufferedImage image = XiamenStripPainter.paint(model);
                        return image == null ? null : toNativeImage(image);
                     }
                  }
               } else {
                  return null;
               }
            } else {
               return null;
            }
         }
      } catch (Throwable var17) {
         LteLog.LOGGER.warn("[lte] route strip: fell back to MTR's route map", var17);
         return null;
      }
   }

   private static PlatformRouteDetails primaryDetails(List<PlatformRouteDetails> all) {
      if (all != null && !all.isEmpty()) {
         for(PlatformRouteDetails details : all) {
            if (details != null && details.circularState == CircularState.NONE && details.stationDetails != null && details.stationDetails.size() >= 2) {
               return details;
            }
         }

         return null;
      } else {
         return null;
      }
   }

   private static XiamenStripPainter.Interchange[] interchanges(DecorConfig cfg, List<PlatformRouteDetails> allDetails, List<StationDetails> stations, String routeName, Route route) {
      Set<Integer> ownColors = new HashSet();
      Set<String> ownNames = new HashSet();
      if (allDetails != null) {
         for(PlatformRouteDetails details : allDetails) {
            if (details != null) {
               ownColors.add(details.routeColor & 16777215);
               ownNames.add(XiamenRouteStyle.shortName(details.routeName));
            }
         }
      }

      ownColors.add(XiamenRouteStyle.lineColor(cfg, route, routeName) & 16777215);
      ownNames.add(XiamenRouteStyle.shortName(routeName));
      List<XiamenStripPainter.Interchange> found = new ArrayList();

      for(int i = 0; i < stations.size(); ++i) {
         StationDetails station = (StationDetails)stations.get(i);
         List<ColorNameTuple> tuples = stationInterchangeTuples(route, i, station == null ? null : station.stationName, ownColors, ownNames);
         if (tuples.isEmpty() && station != null) {
            tuples = foreignTuples(station.interchangeRoutes, ownColors, ownNames);
         }

         for(ColorNameTuple tuple : tuples) {
            Route swapRoute = XiamenRouteStyle.findRouteByName(tuple.name);
            Integer override = XiamenRouteStyle.overrideColor(cfg, swapRoute, tuple.name);
            int rgb;
            if (override != null) {
               rgb = override;
            } else if ((tuple.color & 16777215) != 0) {
               rgb = tuple.color & 16777215;
            } else {
               rgb = XiamenRouteStyle.lineColor(cfg, swapRoute, tuple.name);
            }

            found.add(XiamenStripPainter.Interchange.ofLine(i, rgb, XiamenRouteStyle.lineNumber(swapRoute, tuple.name), tuple.name));
         }
      }

      return found.isEmpty() ? null : (XiamenStripPainter.Interchange[])found.toArray(new XiamenStripPainter.Interchange[0]);
   }

   private static List<ColorNameTuple> stationInterchangeTuples(Route route, int index, String expectedStationName, Set<Integer> ownColors, Set<String> ownNames) {
      if (route != null && route.platformIds != null && index >= 0 && index < route.platformIds.size()) {
         long platformId = ((RoutePlatform)route.platformIds.get(index)).platformId;
         Station station = (Station)ClientData.DATA_CACHE.platformIdToStation.get(platformId);
         if (station == null) {
            return Collections.emptyList();
         } else if (expectedStationName != null && !expectedStationName.isEmpty() && !XiamenStripPainter.cjkPart(expectedStationName).equals(XiamenStripPainter.cjkPart(station.name))) {
            return Collections.emptyList();
         } else {
            Map<Integer, ColorNameTuple> all = (Map)ClientData.DATA_CACHE.stationIdToRoutes.get(station.id);
            return all == null ? Collections.emptyList() : foreignTuples(all.values(), ownColors, ownNames);
         }
      } else {
         return Collections.emptyList();
      }
   }

   private static List<ColorNameTuple> foreignTuples(Collection<ColorNameTuple> tuples, Set<Integer> ownColors, Set<String> ownNames) {
      if (tuples != null && !tuples.isEmpty()) {
         List<ColorNameTuple> found = new ArrayList();

         for(ColorNameTuple tuple : tuples) {
            if (tuple != null && tuple.name != null && !tuple.name.isEmpty() && !ownColors.contains(tuple.color & 16777215) && !ownNames.contains(XiamenRouteStyle.shortName(tuple.name))) {
               boolean dup = false;

               for(ColorNameTuple kept : found) {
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

   public static NativeImage directionArrow(long platformId, boolean hasLeft, boolean hasRight, boolean showToString, float aspectRatio) {
      try {
         if (!XiamenRouteScope.active()) {
            return null;
         } else {
            DecorConfig cfg = DecorConfig.get();
            if (cfg != null && cfg.xiamenRouteStrip) {
               if (!(aspectRatio > 0.05F)) {
                  return null;
               } else {
                  List<PlatformRouteDetails> all = ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
                  if (all != null && !all.isEmpty()) {
                     StringBuilder cjk = new StringBuilder();
                     StringBuilder en = new StringBuilder();

                     for(PlatformRouteDetails details : all) {
                        if (details != null && details.stationDetails != null && !details.stationDetails.isEmpty()) {
                           int index = Math.max(0, Math.min(details.stationDetails.size() - 1, details.currentStationIndex));
                           StationDetails station = (StationDetails)details.stationDetails.get(index);
                           String rawName = station == null ? "" : station.stationName;
                           if (rawName != null && !rawName.trim().isEmpty()) {
                              String cjkName = XiamenStripPainter.cjkPart(rawName);
                              String enName = XiamenStripPainter.enPart(rawName);
                              if (!cjkName.isEmpty() && cjk.indexOf(cjkName) < 0) {
                                 if (cjk.length() > 0) {
                                    cjk.append('\uff0f');
                                 }

                                 cjk.append(cjkName);
                              }

                              if (!enName.isEmpty() && en.indexOf(enName) < 0) {
                                 if (en.length() > 0) {
                                    en.append(" / ");
                                 }

                                 en.append(enName);
                              }
                           }
                        }
                     }

                     if (cjk.length() == 0 && en.length() == 0) {
                        return null;
                     } else {
                        BufferedImage image = XiamenDirectionPanel.paint(cjk.toString(), en.toString(), aspectRatio, hasLeft, hasRight);
                        return image == null ? null : toNativeImage(image);
                     }
                  } else {
                     return null;
                  }
               }
            } else {
               return null;
            }
         }
      } catch (Throwable var17) {
         LteLog.LOGGER.warn("[lte] direction panel: fell back to MTR's direction arrow", var17);
         return null;
      }
   }

   /**
    * <b>本站站名板</b>：门洞正上方那一格的站名段。
    *
    * <p>与 MTR 3.6（1.20.1）的 {@code RouteMapGenerator#generateStationName} 观感一致：
    * 画布高 {@link XiamenDirectionPanel#IMG_HEIGHT}、宽 = 高 × 面板宽高比，<b>背景不铺</b>
    * （{@code transparent} 时才全透明），黑字居中，中文大字在上、英文小字在下。
    * 旧版 MTR 3.2.2 只有 {@code generateSingleRowStationName}（白底 + 单行、字偏在一边），
    * 所以吊板站名段不能再用 MTR 那张图。</p>
    *
    * @param platformId  面板所属站台（{@code BlockEntityRouteBase#getPlatformId}）
    * @param aspectRatio 面板 宽/高
    * @param transparent {@code true} = 透明底（吊板，白板来自方块模型）；{@code false} = 白底（半高玻璃）
    * @return {@code null} = 这一帧不画（拿不到站名 / 宽高比非法 / 任何异常）
    */
   public static NativeImage stationPlate(long platformId, float aspectRatio, boolean transparent) {
      try {
         if (!(aspectRatio > 0.05F)) {
            return null;
         } else {
            String raw = stationNameOf(platformId);
            if (raw == null || raw.trim().isEmpty()) {
               return null;
            } else {
               BufferedImage image = XiamenDirectionPanel.stationPlate(XiamenStripPainter.cjkPart(raw), XiamenStripPainter.enPart(raw), aspectRatio, transparent);
               return image == null ? null : toNativeImage(image);
            }
         }
      } catch (Throwable var6) {
         LteLog.LOGGER.warn("[lte] station plate: skipped this frame", var6);
         return null;
      }
   }

   /**
    * 站台所属车站的名字（MTR 的存储格式 {@code 中文|English}）。
    *
    * <p>MTR 3.2.2 的 {@code RouteMapGenerator#getStationName(long)} 是 <b>private</b>
    * （{@code javap -p} 核对过，2026-12-06），所以走同一个来源的公开入口：
    * 先 {@code ClientData.DATA_CACHE.platformIdToStation}（站台 → 车站，直接、不依赖线路数据是否下发），
    * 再退回线路数据里的「当前站」站名（与「往 XX 方向」段同一来源）。</p>
    */
   private static String stationNameOf(long platformId) {
      try {
         Station station = (Station)ClientData.DATA_CACHE.platformIdToStation.get(Long.valueOf(platformId));
         if (station != null && station.name != null && !station.name.trim().isEmpty()) {
            return station.name;
         }
      } catch (Throwable ignored) {
         // 映射表还没建好：走下面的兜底。
      }

      try {
         List<PlatformRouteDetails> all = ClientData.DATA_CACHE.requestPlatformIdToRoutes(platformId);
         if (all != null) {
            for(PlatformRouteDetails details : all) {
               if (details == null || details.stationDetails == null || details.stationDetails.isEmpty()) {
                  continue;
               }

               int index = Math.max(0, Math.min(details.stationDetails.size() - 1, details.currentStationIndex));
               StationDetails station = (StationDetails)details.stationDetails.get(index);
               String name = station == null ? null : station.stationName;
               if (name != null && !name.trim().isEmpty()) {
                  return name;
               }
            }
         }
      } catch (Throwable ignored) {
         // 没有线路数据：这一帧不画站名。
      }

      return null;
   }

   private static int abgr(int argb) {
      return argb & -16711936 | (argb & 16711680) >>> 16 | (argb & 255) << 16;
   }

   private static NativeImage toNativeImage(BufferedImage image) {
      int w = image.getWidth();
      int h = image.getHeight();
      int[] argb = image.getRGB(0, 0, w, h, (int[])null, 0, w);
      NativeImage nativeImage = new NativeImage(Format.RGBA, w, h, false);

      for(int y = 0; y < h; ++y) {
         int row = y * w;

         for(int x = 0; x < w; ++x) {
            int color = argb[row + x];
            int a = color >>> 24 & 255;
            int quantized = a < 64 ? 0 : -16777216 | color & 16777215;
            nativeImage.setPixelRGBA(x, y, abgr(quantized));
         }
      }

      return nativeImage;
   }
}
