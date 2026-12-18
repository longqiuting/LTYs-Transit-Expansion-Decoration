package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import dev.js.mtrheadlight.forge.platform.ServerEvents;

public final class XiamenEsbNet {
   public static final ResourceLocation CHANNEL = new ResourceLocation("mtrlte", "esb_alert");
   public static final byte KIND_SET = 0;
   public static final byte KIND_CLEAR = 1;
   public static final byte KIND_SYNC = 2;
   private static final Map<Long, XiamenEsbNet.Alert> ALERTS = new LinkedHashMap();
   private static final Map<UUID, ResourceKey<Level>> PLAYER_DIMENSION = new LinkedHashMap();
   private static boolean registered;

   private XiamenEsbNet() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            Net.onJoin((player, server) -> {
               try {
                  PLAYER_DIMENSION.put(player.getUUID(), player.level().dimension());
                  sendSync(player, server);
               } catch (Throwable var4) {
               }

            });
            Net.onPlayerLogout((player, server) -> PLAYER_DIMENSION.remove(player.getUUID()));
            ServerEvents.serverTick((server) -> {
               try {
                  for(ServerPlayer player : server.getPlayerList().getPlayers()) {
                     ResourceKey<Level> dimension = player.level().dimension();
                     ResourceKey<Level> last = (ResourceKey)PLAYER_DIMENSION.put(player.getUUID(), dimension);
                     if (!dimension.equals(last)) {
                        sendSync(player, server);
                     }
                  }
               } catch (Throwable var5) {
               }

            });
         } catch (Throwable var1) {
            LteLog.LOGGER.debug("[lte] could not hook the esb alert join sync", var1);
         }

      }
   }

   public static void engaged(MinecraftServer server, ResourceKey<Level> dimension, long platformId, String text) {
      String value = text == null ? "" : text;
      ALERTS.put(platformId, new XiamenEsbNet.Alert(dimension, value));
      if (server != null) {
         FriendlyByteBuf buf = Net.buf();
         buf.writeByte(0);
         buf.writeLong(platformId);
         buf.writeUtf(value, 32767);
         broadcast(server, dimension, buf);
      }
   }

   public static void cleared(MinecraftServer server, ResourceKey<Level> dimension, long platformId) {
      ALERTS.remove(platformId);
      if (server != null) {
         FriendlyByteBuf buf = Net.buf();
         buf.writeByte(1);
         buf.writeLong(platformId);
         broadcast(server, dimension, buf);
      }
   }

   private static void broadcast(MinecraftServer server, ResourceKey<Level> dimension, FriendlyByteBuf buf) {
      ServerLevel world = server.getLevel(dimension);
      if (world != null) {
         for(ServerPlayer player : world.players()) {
            if (player.hasPermissions(2) && Net.canSend(player, CHANNEL)) {
               Net.send(player, CHANNEL, buf);
            }
         }

      }
   }

   public static void sendSync(ServerPlayer player, MinecraftServer server) {
      if (player != null && server != null && Net.canSend(player, CHANNEL)) {
         if (!player.hasPermissions(2)) {
            FriendlyByteBuf empty = Net.buf();
            empty.writeByte(2);
            empty.writeVarInt(0);
            Net.send(player, CHANNEL, empty);
         } else {
            ResourceKey<Level> playerDimension = player.level().dimension();
            List<XiamenEsbState.Engagement> all = new ArrayList<XiamenEsbState.Engagement>(XiamenEsbState.get(server).all());
            Map<Long, String> entries = new LinkedHashMap();

            for(XiamenEsbState.Engagement engagement : all) {
               XiamenEsbNet.Alert alert = (XiamenEsbNet.Alert)ALERTS.get(engagement.platformId);
               String text = alert != null && alert.dimension().equals(engagement.dimension) ? alert.text() : null;
               if (text == null) {
                  text = XiamenEsbDispatch.rebuildAlertText(server, engagement);
                  ALERTS.put(engagement.platformId, new XiamenEsbNet.Alert(engagement.dimension, text));
               }

               if (playerDimension.equals(engagement.dimension)) {
                  entries.put(engagement.platformId, text);
               }
            }

            FriendlyByteBuf buf = Net.buf();
            buf.writeByte(2);
            buf.writeVarInt(entries.size());

            for(Entry<Long, String> entry : entries.entrySet()) {
               buf.writeLong(entry.getKey());
               buf.writeUtf(entry.getValue() == null ? "" : (String)entry.getValue(), 32767);
            }

            Net.send(player, CHANNEL, buf);
         }
      }
   }

   private static record Alert(ResourceKey<Level> dimension, String text) {
   }
}
