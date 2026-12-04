package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.ModifyEntries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item.Properties;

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
         dashboard = (LtedDashboardItem)Registry.register(BuiltInRegistries.ITEM, LTED_DASHBOARD_ID, new LtedDashboardItem((new Properties()).stacksTo(1)));

         try {
            ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, XiamenObjects.GENERIC_DECOR_TAB_ID)).register((ModifyEntries)(entries) -> entries.method_45421(dashboard));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] lted dashboard: could not add it to the generic decor tab", var1);
         }

         LteLog.LOGGER.info("[lte] lted dashboard item: {} (into {})", LTED_DASHBOARD_ID, XiamenObjects.GENERIC_DECOR_TAB_ID);
      }
   }
}
