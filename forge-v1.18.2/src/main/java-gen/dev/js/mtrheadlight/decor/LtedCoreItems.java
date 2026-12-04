package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item.Properties;
import dev.js.mtrheadlight.forge.platform.Reg;

public final class LtedCoreItems {
   public static final ResourceLocation LTED_DASHBOARD_ID = new ResourceLocation("mtrlte", "lted_dashboard");
   private static LtedDashboardItem dashboard;
   private static boolean registered;

   private LtedCoreItems() {
   }

   public static LtedDashboardItem dashboard() {
      return dashboard;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         dashboard = (LtedDashboardItem)Reg.item(LTED_DASHBOARD_ID, new LtedDashboardItem((new Properties()).stacksTo(1)));

         try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.GENERIC_DECOR_TAB_ID).register((entries) -> entries.add(dashboard));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] lted dashboard: could not add the creative tab entry", var1);
         }

         LteLog.LOGGER.info("[lte] lted dashboard item: {}", LTED_DASHBOARD_ID);
      }
   }
}
