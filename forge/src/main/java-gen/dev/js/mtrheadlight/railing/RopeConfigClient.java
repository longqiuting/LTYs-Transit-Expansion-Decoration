package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.forge.platform.Net;

public final class RopeConfigClient {
   private static volatile RopeConfig current = new RopeConfig();

   private RopeConfigClient() {
   }

   public static RopeConfig current() {
      return current;
   }

   public static void set(RopeConfig cfg) {
      RopeConfig copy = cfg == null ? new RopeConfig() : cfg.copy();
      copy.clamp();
      current = copy;
   }

   public static void clear() {
      current = new RopeConfig();
   }

   public static void save(RopeConfig cfg) {
      RopeConfig copy = cfg == null ? new RopeConfig() : cfg.copy();
      copy.clamp();
      current = copy;

      try {
         Net.sendToServer(RopeFenceNet.ID, RopeFenceNet.savePacket(copy));
      } catch (Throwable var3) {
      }

   }
}
