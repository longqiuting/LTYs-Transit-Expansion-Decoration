package dev.js.mtrheadlight.dashboard;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class DashboardRules {
   private DashboardRules() {
   }

   public static boolean isOwnerUuid(DashboardSettings settings, UUID uuid) {
      return settings != null && uuid != null && uuid.equals(settings.owner());
   }

   public static boolean isIntegratedHost(MinecraftServer server, ServerPlayer player) {
      return server != null && player != null && !server.isDedicatedServer() && server.isSingleplayerOwner(player.getGameProfile());
   }

   public static boolean isOwnerCandidate(MinecraftServer server, ServerPlayer player) {
      return isIntegratedHost(server, player) || player != null && player.hasPermissions(4);
   }

   private static boolean isOwner(MinecraftServer server, ServerPlayer player) {
      if (server != null && player != null) {
         return isIntegratedHost(server, player) ? true : isOwnerUuid(DashboardState.get(server).get(), player.getUUID());
      } else {
         return false;
      }
   }

   public static boolean canPsl(MinecraftServer server, ServerPlayer player) {
      if (server != null && player != null) {
         return isOwner(server, player) ? true : DashboardState.get(server).get().allowed(DashboardScope.PSL, player.getUUID(), true);
      } else {
         return true;
      }
   }

   public static boolean canEsb(MinecraftServer server, ServerPlayer player) {
      if (server != null && player != null) {
         if (isOwner(server, player)) {
            return true;
         } else {
            DashboardSettings settings = DashboardState.get(server).get();
            return settings.esbRequireOp() ? player.hasPermissions(2) : settings.allowed(DashboardScope.ESB, player.getUUID(), true);
         }
      } else {
         return true;
      }
   }

   public static boolean canEdit(MinecraftServer server, ServerPlayer player) {
      if (server != null && player != null) {
         if (isOwner(server, player)) {
            return true;
         } else {
            DashboardSettings settings = DashboardState.get(server).get();
            Boolean override = settings.override(DashboardScope.EDIT, player.getUUID());
            if (override != null) {
               return override;
            } else {
               return player.hasPermissions(4) || !server.isDedicatedServer();
            }
         }
      } else {
         return true;
      }
   }

   public static boolean canOpenClient(Player player, boolean singleplayer) {
      if (player == null) {
         return true;
      } else if (singleplayer) {
         return true;
      } else {
         DashboardSettings settings = DashboardCache.live();
         if (isOwnerUuid(settings, player.getUUID())) {
            return true;
         } else {
            Boolean override = settings.override(DashboardScope.EDIT, player.getUUID());
            return override != null ? override : player.hasPermissions(4);
         }
      }
   }

   public static boolean shownAllowed(DashboardSettings settings, DashboardScope scope, UUID uuid, UUID self, boolean selfOp4, boolean singleplayer) {
      if (isOwnerUuid(settings, uuid)) {
         return true;
      } else {
         Boolean override = settings.override(scope, uuid);
         if (override != null) {
            return override;
         } else {
            boolean var10000;
            switch(scope) {
            case PSL:
            case ESB:
               var10000 = true;
               break;
            case EDIT:
               var10000 = uuid != null && uuid.equals(self) && (selfOp4 || singleplayer);
               break;
            default:
               throw new IncompatibleClassChangeError();
            }

            return var10000;
         }
      }
   }
}
