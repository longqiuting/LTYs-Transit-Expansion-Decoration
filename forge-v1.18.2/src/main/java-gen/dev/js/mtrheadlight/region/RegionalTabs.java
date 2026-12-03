package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.TabIcons;
import dev.js.mtrheadlight.compat.FabricItemGroup;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class RegionalTabs {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation FUZHOU_TAB_ID = new ResourceLocation("mtrlte", "fuzhou");
   public static final ResourceLocation SHENZHEN_TAB_ID = new ResourceLocation("mtrlte", "shenzhen");
   public static final ResourceLocation MTR_HK_TAB_ID = new ResourceLocation("mtrlte", "mtr_hk");
   private static boolean registered;

   private RegionalTabs() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         TabIcons.register();
         register(FUZHOU_TAB_ID, "itemGroup.mtrlte.fuzhou", TabIcons.fuzhou());
         register(SHENZHEN_TAB_ID, "itemGroup.mtrlte.shenzhen", TabIcons.shenzhen());
         register(MTR_HK_TAB_ID, "itemGroup.mtrlte.mtr_hk", TabIcons.mtrHk());
         LteLog.LOGGER.info("[lte] regional tabs: {} / {} / {}", new Object[]{FUZHOU_TAB_ID, SHENZHEN_TAB_ID, MTR_HK_TAB_ID});
      }
   }

   private static void register(ResourceLocation id, String titleKey, Item icon) {
      FabricItemGroup.builder(id).displayName(new TranslatableComponent(titleKey)).icon(() -> new ItemStack(icon)).build();
   }
}
