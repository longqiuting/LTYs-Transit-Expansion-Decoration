package dev.js.mtrheadlight.dashboard;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class DashboardNet {
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "dashboard_cfg");
   public static final byte KIND_SNAPSHOT = 0;
   public static final byte KIND_SAVE = 1;
   private static boolean registered;

   private DashboardNet() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            Net.registerServer(ID, (server, player, buf) -> {
               DashboardSettings incoming;
               try {
                  if (buf.readByte() != 1) {
                     return;
                  }

                  incoming = DashboardSettings.readBuf(buf);
               } catch (Throwable var7) {
                  return;
               }

               server.execute(() -> applySave(server, player, incoming));
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] dashboard channel unavailable", var2);
         }

         try {
            Net.onJoin((player, server) -> {
               try {
                  ServerPlayer playerLted = player;
                  DashboardState state = DashboardState.get(server);
                  boolean ownerChanged = state.ensureOwner(server, playerLted);
                  boolean changed = state.registerKnown(playerLted.getUUID(), playerLted.getScoreboardName());
                  if (!changed && !ownerChanged) {
                     send(playerLted, server);
                  } else {
                     broadcast(server, state);
                  }
               } catch (Throwable var7) {
               }

            });
         } catch (Throwable var1) {
            LteLog.LOGGER.debug("[lte] could not hook the dashboard join sync", var1);
         }

      }
   }

   public static FriendlyByteBuf snapshotPacket(DashboardSettings settings) {
      FriendlyByteBuf buf = Net.buf();
      buf.writeByte(0);
      (settings == null ? new DashboardSettings() : settings).writeBuf(buf);
      return buf;
   }

   public static void send(ServerPlayer player, MinecraftServer server) {
      if (player != null && Net.canSend(player, ID)) {
         Net.send(player, ID, snapshotPacket(DashboardState.get(server).get()));
      }
   }

   public static void broadcast(MinecraftServer server, DashboardState state) {
      if (server != null && state != null) {
         FriendlyByteBuf buf = snapshotPacket(state.get());

         for(ServerPlayer player : Net.allPlayers(server)) {
            if (Net.canSend(player, ID)) {
               Net.send(player, ID, buf);
            }
         }

      }
   }

   public static FriendlyByteBuf savePacket(DashboardSettings settings) {
      FriendlyByteBuf buf = Net.buf();
      buf.writeByte(1);
      (settings == null ? new DashboardSettings() : settings).writeBuf(buf);
      return buf;
   }

   private static void applySave(MinecraftServer server, ServerPlayer player, DashboardSettings incoming) {
      if (server != null && player != null && incoming != null) {
         DashboardState state = DashboardState.get(server);
         state.ensureOwner(server, player);
         if (!DashboardRules.canEdit(server, player)) {
            player.displayClientMessage(Component.translatable("message.mtrlte.dashboard.denied"), false);
            send(player, server);
            LteLog.LOGGER.info("[lte] dashboard save refused for {}", player.getScoreboardName());
         } else {
            if (state.get().owner() == null) {
               state.claimOwner(player.getUUID());
            }

            state.set(incoming);
            broadcast(server, state);
         }
      }
   }
}
