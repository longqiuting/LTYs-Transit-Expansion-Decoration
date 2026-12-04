package dev.js.mtrheadlight;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.js.mtrheadlight.decor.LtedDashboardScreen;

public final class ModMenuIntegration implements ModMenuApi {
   public ConfigScreenFactory<?> getModConfigScreenFactory() {
      return (parent) -> {
         try {
            return new LtedDashboardScreen(parent);
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] could not build the LTED dashboard screen", var2);
            return parent;
         }
      };
   }
}
