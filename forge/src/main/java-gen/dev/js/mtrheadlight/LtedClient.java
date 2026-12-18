package dev.js.mtrheadlight;

import com.mojang.blaze3d.platform.InputConstants.Type;
import dev.js.mtrheadlight.bind.PidsStationResolver;
import dev.js.mtrheadlight.dashboard.DashboardClient;
import dev.js.mtrheadlight.decor.DecorClient;
import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.decor.LtedDashboardScreen;
import dev.js.mtrheadlight.logo.LogoClient;
import dev.js.mtrheadlight.pole.PoleClient;
import dev.js.mtrheadlight.railing.RailingGlassClient;
import dev.js.mtrheadlight.railing.RopeFenceClient;
import dev.js.mtrheadlight.region.RegionalLogosClient;
import dev.js.mtrheadlight.region.fuzhou.FuzhouLedTextures;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachinesClient;
import dev.js.mtrheadlight.region.hk.DestinationColors;
import dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer;
import dev.js.mtrheadlight.region.hk.HkDestinationLights;
import dev.js.mtrheadlight.region.hk.MosaicClient;
import dev.js.mtrheadlight.security.SecurityClient;
import dev.js.mtrheadlight.xiamen.XiamenClient;
import dev.js.mtrheadlight.xiamen.charger.ChargerClient;
import dev.js.mtrheadlight.xiamen.dep.DepOnWallClient;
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
import dev.js.mtrheadlight.forge.platform.ClientInit;
import dev.js.mtrheadlight.forge.platform.Renderers;
import net.minecraft.client.KeyMapping;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Ticks;
import dev.js.mtrheadlight.forge.platform.Keys;

public final class LtedClient implements ClientInit {
   private static boolean PENDING_CLEAR;
   private static KeyMapping openDashboardKey;

   public void onInitializeClient() {
      DecorConfig.load();
      openDashboardKey = Keys.register(new KeyMapping("key.mtrlte.open_dashboard", Type.KEYSYM, 75, "key.categories.mtrlte"));
      Ticks.client((client) -> {
         while(openDashboardKey.consumeClick()) {
            if (client.screen == null) {
               LtedDashboardScreen.open();
            }
         }

      });
      Commands.register();
      DashboardClient.register();
      (new XiamenClient()).onInitializeClient();
      (new RegionalLogosClient()).onInitializeClient();
      (new FuzhouMachinesClient()).onInitializeClient();
      MosaicClient.init();
      PslObjects.registerClient();
      XiamenEsbObjects.registerClient();
      ExitSignObjects.registerClient();
      Renderers.ber(HkDestinationLights.entityType(), (context) -> new HkDestinationLightRenderer());
      (new WallSignClient()).onInitializeClient();
      (new RailingGlassClient()).onInitializeClient();
      RopeFenceClient.register();
      (new DecorClient()).onInitializeClient();
      (new PoleClient()).onInitializeClient();
      (new PidsXiamenClient()).onInitializeClient();
      (new PsdLcdClient()).onInitializeClient();
      (new DepOnWallClient()).onInitializeClient();
      (new LogoClient()).onInitializeClient();
      (new XiamenMachinesClient()).onInitializeClient();
      (new ChargerClient()).onInitializeClient();
      (new DrinksMachineClient()).onInitializeClient();
      (new SecurityClient()).onInitializeClient();
      (new FangsuPsdClient()).onInitializeClient();
      Net.onDisconnect(() -> PENDING_CLEAR = true);
      Ticks.client((client) -> {
         if (PENDING_CLEAR) {
            PENDING_CLEAR = false;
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
   }
}
