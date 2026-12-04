package dev.js.mtrheadlight.logo;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.ModifyEntries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;

public final class LogoObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation XIAMEN_ID = new ResourceLocation("mtrlte", "xiamen_logo");
   public static final ResourceLocation JIAOMEI_ID = new ResourceLocation("mtrlte", "jiaomei_logo");
   public static final ResourceLocation LTE_ID = new ResourceLocation("mtrlte", "lte_logo");
   private static LogoBlock xiamenLogo;
   private static LogoBlock jiaomeiLogo;
   private static LogoBlock lteLogo;
   private static Item xiamenItem;
   private static Item jiaomeiItem;
   private static Item lteItem;
   private static boolean registered;

   private LogoObjects() {
   }

   public static LogoBlock xiamenLogo() {
      return xiamenLogo;
   }

   public static LogoBlock jiaomeiLogo() {
      return jiaomeiLogo;
   }

   public static LogoBlock lteLogo() {
      return lteLogo;
   }

   public static Item lteItem() {
      return lteItem;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         xiamenLogo = registerBlock(XIAMEN_ID);
         xiamenItem = registerItem(XIAMEN_ID, xiamenLogo);
         jiaomeiLogo = registerBlock(JIAOMEI_ID);
         jiaomeiItem = registerItem(JIAOMEI_ID, jiaomeiLogo);
         lteLogo = registerBlock(LTE_ID);
         lteItem = registerItem(LTE_ID, lteLogo);

         try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.CORE_TAB_ID).register((ModifyEntries)(entries) -> {
               entries.method_45421(xiamenItem);
               entries.method_45421(jiaomeiItem);
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] logo blocks: could not add to the core tab", var2);
         }

         try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.GENERIC_DECOR_TAB_ID).register((ModifyEntries)(entries) -> entries.method_45421(lteItem));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] logo blocks: could not add to the generic decor tab", var1);
         }

         LteLog.LOGGER.info("[lte] logo blocks: {} / {} / {}", new Object[]{XIAMEN_ID, JIAOMEI_ID, LTE_ID});
      }
   }

   private static LogoBlock registerBlock(ResourceLocation id) {
      return (LogoBlock)Registry.register(BuiltInRegistries.BLOCK, id, new LogoBlock(Properties.of(Material.METAL).color(MaterialColor.METAL).requiresCorrectToolForDrops().strength(2.0F).lightLevel((state) -> 10)));
   }

   private static Item registerItem(ResourceLocation id, LogoBlock block) {
      return (Item)Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new net.minecraft.world.item.Item.Properties()));
   }
}
