package dev.js.mtrheadlight;

import dev.js.mtrheadlight.decor.DecorClient;
import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.logo.LogoClient;
import dev.js.mtrheadlight.railing.RailingGlassClient;
import dev.js.mtrheadlight.security.SecurityClient;
import dev.js.mtrheadlight.xiamen.XiamenClient;
import dev.js.mtrheadlight.xiamen.charger.ChargerClient;
import dev.js.mtrheadlight.xiamen.dep.DepOnWallClient;
import dev.js.mtrheadlight.xiamen.drinks.DrinksMachineClient;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdClient;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachinesClient;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenClient;
import dev.js.mtrheadlight.xiamen.pids.PsdLcdClient;
import dev.js.mtrheadlight.xiamen.sign.WallSignClient;
import dev.js.mtrheadlight.forge.platform.ClientInit;

public final class LtedClient implements ClientInit {
   public void onInitializeClient() {
      DecorConfig.load();
      Commands.register();
      (new XiamenClient()).onInitializeClient();
      (new WallSignClient()).onInitializeClient();
      (new RailingGlassClient()).onInitializeClient();
      (new DecorClient()).onInitializeClient();
      (new PidsXiamenClient()).onInitializeClient();
      (new PsdLcdClient()).onInitializeClient();
      (new DepOnWallClient()).onInitializeClient();
      (new LogoClient()).onInitializeClient();
      (new dev.js.mtrheadlight.region.RegionalLogosClient()).onInitializeClient();
      (new dev.js.mtrheadlight.region.fuzhou.FuzhouMachinesClient()).onInitializeClient();
      dev.js.mtrheadlight.region.hk.MosaicClient.init();
      // 第 3 批：PSL（cutout + 面板/门覆写接收器 + 第三方门补推）/ 紧急停车按钮 / 安全出口标志。
      (new dev.js.mtrheadlight.xiamen.psl.PslClient()).onInitializeClient();
      dev.js.mtrheadlight.xiamen.esb.XiamenEsbObjects.registerClient();
      dev.js.mtrheadlight.xiamen.exit.ExitSignObjects.registerClient();
      dev.js.mtrheadlight.forge.platform.Renderers.ber(
              dev.js.mtrheadlight.region.hk.HkDestinationLights.entityType(),
              dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer::new);
      (new XiamenMachinesClient()).onInitializeClient();
      (new ChargerClient()).onInitializeClient();
      (new DrinksMachineClient()).onInitializeClient();
      (new SecurityClient()).onInitializeClient();
      (new FangsuPsdClient()).onInitializeClient();
   }
}
