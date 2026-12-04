package dev.js.mtrheadlight;

import dev.js.mtrheadlight.clock.ClockObjects;
import dev.js.mtrheadlight.decor.DecorBlocks;
import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.decor.GenericDecorOrder;
import dev.js.mtrheadlight.decor.LtedCoreItems;
import dev.js.mtrheadlight.decor.RccPlatforms;
import dev.js.mtrheadlight.logo.LogoObjects;
import dev.js.mtrheadlight.pole.PoleBlocks;
import dev.js.mtrheadlight.railing.RailingGlassBlocks;
import dev.js.mtrheadlight.railing.RailingWallBlocks;
import dev.js.mtrheadlight.region.RegionalLogos;
import dev.js.mtrheadlight.region.RegionalMachines;
import dev.js.mtrheadlight.region.RegionalTabs;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachines;
import dev.js.mtrheadlight.region.hk.HkDestinationLights;
import dev.js.mtrheadlight.region.hk.HkMosaicTiles;
import dev.js.mtrheadlight.security.SecurityObjects;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import dev.js.mtrheadlight.xiamen.charger.ChargerObjects;
import dev.js.mtrheadlight.xiamen.dep.DepOnRoofObjects;
import dev.js.mtrheadlight.xiamen.dep.DepOnWallObjects;
import dev.js.mtrheadlight.xiamen.dep.DepPoleObjects;
import dev.js.mtrheadlight.xiamen.drinks.DrinksMachineObjects;
import dev.js.mtrheadlight.xiamen.esb.XiamenEsbObjects;
import dev.js.mtrheadlight.xiamen.exit.ExitSignObjects;
import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlocks;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdBlocks;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachines;
import dev.js.mtrheadlight.xiamen.pids.PidsAdSetNet;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenNet;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenObjects;
import dev.js.mtrheadlight.xiamen.pids.PsdLcdObjects;
import dev.js.mtrheadlight.xiamen.psl.PslObjects;
import dev.js.mtrheadlight.xiamen.sign.StationSignObjects;
import dev.js.mtrheadlight.xiamen.sign.WallSignObjects;
import dev.js.mtrheadlight.xiamen.ticket.XiamenTicketGates;
import dev.js.mtrheadlight.forge.platform.CommonInit;

public final class Lted1182 implements CommonInit {
   public static final String MOD_ID = "mtrlte";

   public void onInitialize() {
      try {
         DecorConfig.load();
      } catch (Throwable var2) {
         LteLog.LOGGER.warn("[lte] could not load the decor config", var2);
      }

      module("lted core items", LtedCoreItems::register);
      XiamenObjects.register();
      PslObjects.register();
      XiamenEsbObjects.register();
      ExitSignObjects.register();
      FangsuPsdBlocks.register();
      module("regional tabs", RegionalTabs::register);
      module("regional logo blocks", RegionalLogos::register);
      module("fuzhou ticket machine", FuzhouMachines::register);
      module("hk destination light", HkDestinationLights::register);
      module("hk mosaic tile", HkMosaicTiles::register);
      module("wall sign blocks", WallSignObjects::register);
      module("logo blocks", LogoObjects::register);
      module("railing wall", RailingWallBlocks::register);
      module("railing glass", RailingGlassBlocks::register);
      module("decor blocks", DecorBlocks::register);
      module("amtr pole blocks", PoleBlocks::register);
      module("rcc platforms", RccPlatforms::register);
      module("xiamen pids blocks", PidsXiamenObjects::register);
      module("psd lcd block", PsdLcdObjects::register);
      module("xiamen pids channel", PidsXiamenNet::registerServer);
      module("xiamen pids ad set channel", PidsAdSetNet::register);
      module("station sign blocks", StationSignObjects::register);
      module("xiamen ticket / balance machines", XiamenMachines::register);
      module("mtr hk ticket machine", RegionalMachines::register);
      module("power bank charger", ChargerObjects::register);
      module("drinks machine", DrinksMachineObjects::register);
      module("clock blocks", ClockObjects::register);
      module("security blocks", SecurityObjects::register);
      module("dep on wall block", DepOnWallObjects::register);
      module("dep on roof block", DepOnRoofObjects::register);
      module("dep pole block", DepPoleObjects::register);
      module("xiamen ticket gates", XiamenTicketGates::register);
      module("xiamen eyecandy decorations", EyecandyBlocks::register);
      GenericDecorOrder.pin();
      LteLog.LOGGER.info("[lte] 1.18.2 xiamen psd + machines/display content initialised");
   }

   private static void module(String name, Runnable body) {
      try {
         body.run();
      } catch (Throwable var3) {
         LteLog.LOGGER.error("[lte] {} registration aborted (the rest of the mod keeps working)", name, var3);
      }

   }
}
