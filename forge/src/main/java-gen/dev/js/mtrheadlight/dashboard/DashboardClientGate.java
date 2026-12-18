package dev.js.mtrheadlight.dashboard;

import net.minecraft.client.Minecraft;

public final class DashboardClientGate {
   private DashboardClientGate() {
   }

   public static boolean canOpen() {
      Minecraft client = Minecraft.getInstance();
      return client != null && client.player != null ? DashboardRules.canOpenClient(client.player, client.isLocalServer()) : true;
   }
}
