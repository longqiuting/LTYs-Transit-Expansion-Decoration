package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class RopeFenceNet {
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "rope_fence_config");
   public static final byte KIND_OPEN = 0;
   public static final byte KIND_SNAPSHOT = 1;
   public static final byte KIND_SAVE = 2;
   private static boolean registered;

   private RopeFenceNet() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            Net.registerServer(ID, (server, player, buf) -> {
               byte kind;
               RopeConfig cfg;
               try {
                  kind = buf.readByte();
                  cfg = kind == 2 ? RopeConfig.readBuf(buf) : null;
               } catch (Throwable var8) {
                  return;
               }

               server.execute(() -> {
                  if (kind == 2 && cfg != null) {
                     applySave(server, player, cfg);
                  }

               });
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] rope fence config channel unavailable", var2);
         }

         try {
            Net.onJoin((player, server) -> {
               try {
                  sendSnapshot(player, server);
               } catch (Throwable var4) {
               }

            });
         } catch (Throwable var1) {
            LteLog.LOGGER.debug("[lte] could not hook the rope fence config join sync", var1);
         }

      }
   }

   public static void open(ServerPlayer player) {
      if (player != null) {
         try {
            MinecraftServer server = player.getServer();
            RopeConfig cfg = RopeConfigState.get(server).get(player.getUUID());
            send(player, (byte)0, cfg);
         } catch (Throwable var3) {
            LteLog.LOGGER.warn("[lte] rope fence config panel could not open for {}", player.getScoreboardName(), var3);
         }

      }
   }

   public static void sendSnapshot(ServerPlayer player, MinecraftServer server) {
      if (player != null) {
         send(player, (byte)1, RopeConfigState.get(server).get(player.getUUID()));
      }
   }

   private static void send(ServerPlayer player, byte kind, RopeConfig cfg) {
      if (player != null && Net.canSend(player, ID)) {
         FriendlyByteBuf buf = Net.buf();
         buf.writeByte(kind);
         (cfg == null ? new RopeConfig() : cfg).writeBuf(buf);
         Net.send(player, ID, buf);
      }
   }

   public static FriendlyByteBuf savePacket(RopeConfig cfg) {
      FriendlyByteBuf buf = Net.buf();
      buf.writeByte(2);
      (cfg == null ? new RopeConfig() : cfg).writeBuf(buf);
      return buf;
   }

   private static void applySave(MinecraftServer server, ServerPlayer player, RopeConfig cfg) {
      if (server != null && player != null && cfg != null) {
         RopeConfig copy = cfg.copy();
         copy.clamp();
         if (!copy.iconUrl.isEmpty() && !RopeConfig.isHttpUrl(copy.iconUrl)) {
            copy.iconUrl = "";
         }

         RopeConfigState.get(server).set(player.getUUID(), copy);
         send(player, (byte)1, copy);
      }
   }
}
