package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import dev.js.mtrheadlight.forge.platform.Layers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import dev.js.mtrheadlight.forge.platform.Reg;

public final class XiamenEsbObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "xiamen_emergency_button");
   private static boolean registered;
   private static XiamenEmergencyButton block;

   private XiamenEsbObjects() {
   }

   public static XiamenEmergencyButton block() {
      return block;
   }

   public static void registerClient() {
      try {
         Layers.put(block, RenderType.cutout());
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] emergency button cutout layer unavailable", var1);
      }

   }

   public static void register() {
      if (!registered) {
         registered = true;
         XiamenEmergencyButton.registerSound();
         block = (XiamenEmergencyButton)Reg.block(ID, new XiamenEmergencyButton(Properties.of().mapColor(MapColor.METAL).strength(1.0F, 3.0F).noOcclusion().sound(SoundType.METAL)));
         Item item = (Item)Reg.item(ID, new BlockItem(block, new net.minecraft.world.item.Item.Properties()));

         try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> entries.method_45421(item));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] emergency button could not be added to the Xiamen tab", var2);
         }

         LteLog.LOGGER.info("[lte] xiamen emergency button: {}", ID);
      }
   }
}
