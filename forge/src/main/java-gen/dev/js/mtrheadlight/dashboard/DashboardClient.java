package dev.js.mtrheadlight.dashboard;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;

public final class DashboardClient {
   private static boolean registered;

   private DashboardClient() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            Net.registerClient(DashboardNet.ID, (client, buf) -> {
               DashboardSettings settings;
               try {
                  if (buf.readByte() != 0) {
                     return;
                  }

                  settings = DashboardSettings.readBuf(buf);
               } catch (Throwable var6) {
                  LteLog.LOGGER.warn("[lte] dashboard: bad snapshot packet", var6);
                  return;
               }

               client.execute(() -> DashboardCache.set(settings));
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] dashboard: could not register the client receiver", var2);
         }

         try {
            Net.onDisconnect(() -> DashboardCache.clear());
         } catch (Throwable var1) {
         }

      }
   }

   public static void save(DashboardSettings s) {
      DashboardSettings copy = s == null ? new DashboardSettings() : s.copy();
      DashboardCache.set(copy);

      try {
         if (Net.canSend(DashboardNet.ID)) {
            Net.sendToServer(DashboardNet.ID, DashboardNet.savePacket(copy));
         }
      } catch (Throwable var3) {
      }

   }
}
