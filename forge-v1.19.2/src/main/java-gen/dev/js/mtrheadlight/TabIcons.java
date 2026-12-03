package dev.js.mtrheadlight;
import dev.js.mtrheadlight.forge.platform.Reg;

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
         core = Reg.item(CORE_ID, new Item(new Properties()));
         tools = Reg.item(TOOLS_ID, new Item(new Properties()));
         fuzhou = Reg.item(FUZHOU_ID, new Item(new Properties()));
         shenzhen = Reg.item(SHENZHEN_ID, new Item(new Properties()));
         mtrHk = Reg.item(MTR_HK_ID, new Item(new Properties()));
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
