package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.TabIcons;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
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
         register(SHENZHEN_TAB_ID, "itemGroup.mtrlte.shenzhen", TabIcons.shenzhen());
         register(FUZHOU_TAB_ID, "itemGroup.mtrlte.fuzhou", TabIcons.fuzhou());
         register(MTR_HK_TAB_ID, "itemGroup.mtrlte.mtr_hk", TabIcons.mtrHk());
         LteLog.LOGGER.info("[lte] regional tabs: {} / {} / {}", new Object[]{SHENZHEN_TAB_ID, FUZHOU_TAB_ID, MTR_HK_TAB_ID});
      }
   }

   private static void register(ResourceLocation id, String titleKey, Item icon) {
      Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, id, FabricItemGroup.builder().title(Component.translatable(titleKey)).icon(() -> new ItemStack(icon)).build());
   }
}
