package dev.js.mtrheadlight.decor;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.TabIcons;
import dev.js.mtrheadlight.compat.FabricItemGroup;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;

public final class LtedCoreItems {
   public static final ResourceLocation LTED_DASHBOARD_ID = new ResourceLocation("mtrlte", "lted_dashboard");
   public static final ResourceLocation TOOLS_TAB_ID = new ResourceLocation("mtrlte", "tools");
   private static LtedDashboardItem dashboard;
   private static CreativeModeTab toolsTab;
   private static boolean registered;

   private LtedCoreItems() {
   }

   public static LtedDashboardItem dashboard() {
      return dashboard;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         dashboard = (LtedDashboardItem)Registry.register(Registry.ITEM, LTED_DASHBOARD_ID, new LtedDashboardItem((new Properties()).stacksTo(1)));
         TabIcons.register();
         toolsTab = FabricItemGroup.builder(TOOLS_TAB_ID).displayName(Component.translatable("itemGroup.mtrlte.tools")).icon(() -> new ItemStack(TabIcons.tools())).build();
         ItemGroupEvents.modifyEntriesEvent(TOOLS_TAB_ID).register((entries) -> entries.add(dashboard));
         LteLog.LOGGER.info("[lte] lted dashboard item: {}", LTED_DASHBOARD_ID);
      }
   }

   public static CreativeModeTab tab() {
      return toolsTab;
   }
}
