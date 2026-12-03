package dev.js.mtrheadlight;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;

public final class TabIcons {
   public static final ResourceLocation CORE_ID = new ResourceLocation("mtrlte", "tab_core");
   public static final ResourceLocation TOOLS_ID = new ResourceLocation("mtrlte", "tab_tools");
   public static final ResourceLocation FUZHOU_ID = new ResourceLocation("mtrlte", "tab_fuzhou");
   public static final ResourceLocation SHENZHEN_ID = new ResourceLocation("mtrlte", "tab_shenzhen");
   public static final ResourceLocation MTR_HK_ID = new ResourceLocation("mtrlte", "tab_mtr_hk");
   private static Item core;
   private static Item tools;
   private static Item fuzhou;
   private static Item shenzhen;
   private static Item mtrHk;
   private static boolean registered;

   private TabIcons() {
   }

   public static void register() {
      if (!registered) {
         registered = true;
         core = (Item)Registry.register(Registry.ITEM, CORE_ID, new Item(new Properties()));
         tools = (Item)Registry.register(Registry.ITEM, TOOLS_ID, new Item(new Properties()));
         fuzhou = (Item)Registry.register(Registry.ITEM, FUZHOU_ID, new Item(new Properties()));
         shenzhen = (Item)Registry.register(Registry.ITEM, SHENZHEN_ID, new Item(new Properties()));
         mtrHk = (Item)Registry.register(Registry.ITEM, MTR_HK_ID, new Item(new Properties()));
      }
   }

   public static Item core() {
      register();
      return core;
   }

   public static Item tools() {
      register();
      return tools;
   }

   public static Item fuzhou() {
      register();
      return fuzhou;
   }

   public static Item shenzhen() {
      register();
      return shenzhen;
   }

   public static Item mtrHk() {
      register();
      return mtrHk;
   }
}
