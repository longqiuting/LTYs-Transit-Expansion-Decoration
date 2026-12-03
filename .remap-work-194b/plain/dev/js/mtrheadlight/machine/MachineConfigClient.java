package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.data.RailwayData;
import mtr.data.Route;
import mtr.data.Station;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;

public final class MachineConfigClient {
   private static boolean initialised;

   private MachineConfigClient() {
   }

   public static void init() {
      if (!initialised) {
         initialised = true;

         try {
            ClientPlayNetworking.registerGlobalReceiver(MachineConfigNet.CHANNEL_OPEN, (client, handler, buf, responseSender) -> {
               BlockPos pos = buf.readBlockPos();
               int mode = buf.readVarInt();
               int source = buf.readVarInt();
               int custom = buf.readInt();
               int line = buf.readInt();
               String text = buf.readUtf(128);
               boolean scroll = buf.readBoolean();
               int caps = buf.readVarInt();
               MachineConfig config = new MachineConfig(mode, source, custom, line, text, scroll, caps);
               client.execute(() -> client.setScreen(new MachineConfigScreen(pos, config, routeChoices(pos))));
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] machine config panel unavailable on the client", var1);
         }

      }
   }

   private static List<RouteChoice> routeChoices(BlockPos pos) {
      Map<Integer, RouteChoice> choices = new LinkedHashMap();

      try {
         long platformId = RailwayData.getClosePlatformId(ClientData.PLATFORMS, ClientData.DATA_CACHE, pos, 5, 3, 3);
         Station station = platformId == 0L ? null : (Station)ClientData.DATA_CACHE.platformIdToStation.get(platformId);
         if (station != null) {
            Map<Integer, ClientCache.ColorNameTuple> routes = (Map)ClientData.DATA_CACHE.stationIdToRoutes.get(station.id);
            if (routes != null) {
               for(ClientCache.ColorNameTuple tuple : routes.values()) {
                  int rgb = tuple.color & 16777215;
                  if (rgb != 0) {
                     choices.putIfAbsent(rgb, new RouteChoice(rgb, tuple.name));
                  }
               }
            }
         }
      } catch (Throwable var10) {
      }

      if (choices.isEmpty()) {
         try {
            for(Route route : ClientData.ROUTES) {
               int rgb = route.color & 16777215;
               if (rgb != 0) {
                  choices.putIfAbsent(rgb, new RouteChoice(rgb, route.name));
               }
            }
         } catch (Throwable var9) {
         }
      }

      return new ArrayList(choices.values());
   }
}
