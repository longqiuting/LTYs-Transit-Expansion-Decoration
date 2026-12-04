package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.bind.PidsStationResolver;
import dev.js.mtrheadlight.clock.ClockClient;
import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.region.RegionalLogosClient;
import dev.js.mtrheadlight.region.fuzhou.FuzhouLedTextures;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachinesClient;
import dev.js.mtrheadlight.region.hk.DestinationColors;
import dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer;
import dev.js.mtrheadlight.region.hk.HkDestinationLights;
import dev.js.mtrheadlight.region.hk.MosaicClient;
import dev.js.mtrheadlight.xiamen.charger.ChargerClient;
import dev.js.mtrheadlight.xiamen.drinks.DrinksMachineClient;
import dev.js.mtrheadlight.xiamen.esb.XiamenEsbObjects;
import dev.js.mtrheadlight.xiamen.exit.ExitSignObjects;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdClient;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachinesClient;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenClient;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenConsistTextures;
import dev.js.mtrheadlight.xiamen.pids.PsdLcdClient;
import dev.js.mtrheadlight.xiamen.pids.PsdLcdTextures;
import dev.js.mtrheadlight.xiamen.psl.PslObjects;
import dev.js.mtrheadlight.xiamen.sign.WallSignClient;
import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.Block;

public final class XiamenClient implements ClientModInitializer {
   private static boolean PENDING_TEXTURE_CLEAR;

   public void onInitializeClient() {
      try {
         DecorConfig.load();
      } catch (Throwable var16) {
         LteLog.LOGGER.warn("[lte] could not load the decor config on the client", var16);
      }

      try {
         BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenPSDDoor> factory = RenderPsdDoor::new;
         BlockEntityRendererRegistry.register(XiamenObjects.psdDoorEntityType(), factory);
         LteLog.LOGGER.info("[lte] xiamen door renderer registered: {}", RenderPsdDoor.class.getName());
      } catch (Throwable var15) {
         LteLog.LOGGER.error("[lte] could not register the xiamen door renderer", var15);
      }

      try {
         BlockEntityRendererRegistry.register(XiamenObjects.psdTopEntityType(), (context) -> (BlockEntityRenderer)(new XiamenPsdTopRenderer(context.getBlockEntityRenderDispatcher())));
      } catch (Throwable var14) {
         LteLog.LOGGER.error("[lte] could not register the xiamen psd top renderer", var14);
      }

      try {
         BlockEntityRendererProvider<XiamenPsdBlocks.TileEntityXiamenAPGDoor> factory = RenderPsdApgDoor::new;
         BlockEntityRendererRegistry.register(XiamenObjects.apgDoorEntityType(), factory);
         LteLog.LOGGER.info("[lte] xiamen apg door renderer registered: {}", RenderPsdApgDoor.class.getName());
      } catch (Throwable var13) {
         LteLog.LOGGER.error("[lte] could not register the xiamen apg door renderer", var13);
      }

      try {
         BlockEntityRendererRegistry.register(XiamenObjects.apgGlassEntityType(), (context) -> (BlockEntityRenderer)(new XiamenApgGlassRenderer(context.getBlockEntityRenderDispatcher())));
         LteLog.LOGGER.info("[lte] xiamen apg glass route map renderer registered: {}", XiamenApgGlassRenderer.class.getName());
      } catch (Throwable var12) {
         LteLog.LOGGER.error("[lte] could not register the xiamen apg glass renderer", var12);
      }

      for(XiamenLine line : XiamenLine.values()) {
         XiamenObjects.LineSet set = XiamenObjects.set(line);
         put(set.door, String.valueOf(line) + " psd door");
         put(set.glass, String.valueOf(line) + " psd glass");
         put(set.end, String.valueOf(line) + " psd end");
         put(set.top, String.valueOf(line) + " psd top");
         put(set.apgDoor, String.valueOf(line) + " apg door");
         put(set.apgGlass, String.valueOf(line) + " apg glass");
         put(set.apgEnd, String.valueOf(line) + " apg end");
      }

      put(XiamenObjects.plainApgGlass(), "shenzhen plain apg glass");

      try {
         XiamenPanelCache.registerClientEvents();
      } catch (Throwable var11) {
         LteLog.LOGGER.warn("[lte] could not hook the xiamen panel cache lifecycle", var11);
      }

      try {
         ShenzhenRouteCache.registerClientEvents();
      } catch (Throwable var10) {
         LteLog.LOGGER.warn("[lte] could not hook the shenzhen route cache lifecycle", var10);
      }

      try {
         PslObjects.registerClient();
      } catch (Throwable var9) {
         LteLog.LOGGER.error("[lte] could not set up the PSL client side", var9);
      }

      try {
         XiamenEsbObjects.registerClient();
      } catch (Throwable var8) {
         LteLog.LOGGER.error("[lte] could not set the emergency button render layer", var8);
      }

      try {
         ExitSignObjects.registerClient();
      } catch (Throwable var7) {
         LteLog.LOGGER.error("[lte] could not set the exit sign render layer", var7);
      }

      try {
         (new FangsuPsdClient()).onInitializeClient();
      } catch (Throwable var6) {
         LteLog.LOGGER.error("[lte] could not register the fangsu psd renderers", var6);
      }

      client("regional logos", () -> (new RegionalLogosClient()).onInitializeClient());
      client("fuzhou machine", () -> (new FuzhouMachinesClient()).onInitializeClient());
      client("mosaic tint", MosaicClient::init);
      client("hk destination light", () -> BlockEntityRendererRegistry.register(HkDestinationLights.entityType(), (context) -> new HkDestinationLightRenderer()));
      client("wall signs", () -> (new WallSignClient()).onInitializeClient());
      client("xiamen pids", () -> (new PidsXiamenClient()).onInitializeClient());
      client("psd lcd", () -> (new PsdLcdClient()).onInitializeClient());
      client("xiamen machines", () -> (new XiamenMachinesClient()).onInitializeClient());
      client("power bank charger", () -> (new ChargerClient()).onInitializeClient());
      client("drinks machine", () -> (new DrinksMachineClient()).onInitializeClient());
      client("clock", ClockClient::register);
      client("dynamic texture lifecycle", () -> {
         ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, mc) -> PENDING_TEXTURE_CLEAR = true);
         ClientTickEvents.END_CLIENT_TICK.register((EndTick)(mc) -> {
            if (PENDING_TEXTURE_CLEAR) {
               PENDING_TEXTURE_CLEAR = false;
               FuzhouLedTextures.clear();
               PsdLcdTextures.clear();
               PidsXiamenConsistTextures.clear();
               DestinationColors.clear();
               HkDestinationLightRenderer.clear();
               PidsStationResolver.resetCaches();
            }

            FuzhouLedTextures.sweep();
            PsdLcdTextures.sweep();
            PidsXiamenConsistTextures.sweep();
         });
      });
   }

   private static void client(String what, Runnable body) {
      try {
         body.run();
      } catch (Throwable var3) {
         LteLog.LOGGER.error("[lte] could not set up the {} client side", what, var3);
      }

   }

   private static void put(Block block, String what) {
      if (block != null) {
         try {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderType.cutout());
         } catch (Throwable var3) {
            LteLog.LOGGER.warn("[lte] could not set the cutout layer for the xiamen {} block", what, var3);
         }

      }
   }
}
