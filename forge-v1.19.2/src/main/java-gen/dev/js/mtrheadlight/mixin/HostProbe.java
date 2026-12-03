package dev.js.mtrheadlight.mixin;

public final class HostProbe {
   private static final String MTR_PIDS_RENDERER = "mtr.render.RenderPIDS";
   private static final String TJ_PIDS_RENDERER = "ziyue.tjmetro.render.RenderPIDSTianjin";
   private static final String MTR_PSD_DOOR_RENDERER = "mtr.render.RenderPSDAPGDoor";
   private static final String MTR_ROUTE_MAP = "mtr.client.RouteMapGenerator";
   private static final String MTR_BLOCK_PLATFORM = "mtr.block.BlockPlatform";
   private static final boolean MTR_PIDS = present("mtr.render.RenderPIDS");
   private static final boolean TJ_PIDS = present("ziyue.tjmetro.render.RenderPIDSTianjin");
   private static final boolean MTR_PSD_DOOR = present("mtr.render.RenderPSDAPGDoor");
   private static final boolean MTR_ROUTE_MAP_PRESENT = present("mtr.client.RouteMapGenerator");
   private static final boolean MTR_PLATFORM_BLOCK = present("mtr.block.BlockPlatform");

   private HostProbe() {
   }

   public static boolean mtrPidsRenderer() {
      return MTR_PIDS;
   }

   public static boolean tjPidsRenderer() {
      return TJ_PIDS;
   }

   public static boolean mtrPsdDoorRenderer() {
      return MTR_PSD_DOOR;
   }

   public static boolean mtrRouteMap() {
      return MTR_ROUTE_MAP_PRESENT;
   }

   public static boolean mtrBlockPlatform() {
      return MTR_PLATFORM_BLOCK;
   }

   private static boolean present(String className) {
      String path = className.replace('.', '/') + ".class";

      try {
         ClassLoader own = HostProbe.class.getClassLoader();
         if (own != null && own.getResource(path) != null) {
            return true;
         }
      } catch (Throwable var4) {
      }

      try {
         ClassLoader ctx = Thread.currentThread().getContextClassLoader();
         if (ctx != null && ctx.getResource(path) != null) {
            return true;
         }
      } catch (Throwable var3) {
      }

      return modLoadedFor(className);
   }

   private static boolean modLoadedFor(String className) {
      String modId;
      if (className.startsWith("mtr.")) {
         modId = "mtr";
      } else {
         if (!className.startsWith("ziyue.")) {
            return false;
         }

         modId = "tjmetro";
      }

      try {
         Class<?> loaderClass = Class.forName("net.fabricmc.loader.api.FabricLoader");
         Object loader = loaderClass.getMethod("getInstance").invoke((Object)null);
         return (Boolean)loaderClass.getMethod("isModLoaded", String.class).invoke(loader, modId);
      } catch (Throwable var4) {
         return false;
      }
   }
}
