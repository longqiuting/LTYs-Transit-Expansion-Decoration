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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.forge.platform.ServerEvents;

public final class XiamenEsbObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "xiamen_emergency_button");
   public static final ResourceLocation LINE1_ID = new ResourceLocation("mtrlte", "xiamen_line1_emergency_button");
   public static final ResourceLocation HOTLINE_ID = new ResourceLocation("mtrlte", "xiamen_emergency_hotline");
   private static boolean registered;
   private static XiamenEmergencyButton block;
   private static XiamenEmergencyButton line1Block;
   private static XiamenEmergencyHotlineBlock hotlineBlock;

   private XiamenEsbObjects() {
   }

   public static XiamenEmergencyButton block() {
      return block;
   }

   public static XiamenEmergencyButton line1Block() {
      return line1Block;
   }

   public static XiamenEmergencyHotlineBlock hotlineBlock() {
      return hotlineBlock;
   }

   public static boolean isButton(Block candidate) {
      return candidate != null && (candidate == block || candidate == line1Block);
   }

   public static void registerClient() {
      XiamenEsbClient.register();

      try {
         
         RenderType cutout = RenderType.cutout();
         if (block != null) {
            Layers.put(block, cutout);
         }

         if (line1Block != null) {
            Layers.put(line1Block, cutout);
         }

         if (hotlineBlock != null) {
            Layers.put(hotlineBlock, cutout);
         }
      } catch (Throwable var2) {
         LteLog.LOGGER.warn("[lte] emergency button cutout layer unavailable", var2);
      }

   }

   public static void register() {
      if (!registered) {
         registered = true;
         XiamenEmergencyButton.registerSound();
         XiamenEmergencyHotlineBlock.registerSound();
         XiamenEsbNet.register();

         try {
            ServerEvents.serverTick(XiamenEsbDispatch::tick);
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] emergency button alarm ticker unavailable", var1);
         }

         block = registerButton(ID, "xiamen emergency button (line 2)");
         line1Block = registerButton(LINE1_ID, "xiamen emergency button (line 1)");
         hotlineBlock = (XiamenEmergencyHotlineBlock)registerBlock(HOTLINE_ID, new XiamenEmergencyHotlineBlock(Properties.of().mapColor(MapColor.METAL).strength(1.0F, 3.0F).noOcclusion().sound(SoundType.METAL)));
      }
   }

   private static XiamenEmergencyButton registerButton(ResourceLocation id, String label) {
      return (XiamenEmergencyButton)registerBlock(id, new XiamenEmergencyButton(Properties.of().mapColor(MapColor.METAL).strength(1.0F, 3.0F).noOcclusion().sound(SoundType.METAL)));
   }

   private static Block registerBlock(ResourceLocation id, Block newBlock) {
      Block registeredBlock = (Block)Reg.block(id, newBlock);
      Item item = (Item)Reg.item(id, new BlockItem(registeredBlock, new net.minecraft.world.item.Item.Properties()));

      try {
         Reg.tabEntries(XiamenObjects.CORE_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> entries.method_45421(item));
      } catch (Throwable var5) {
         LteLog.LOGGER.warn("[lte] {} could not be added to the Xiamen tab", id, var5);
      }

      LteLog.LOGGER.info("[lte] {}: {}", id, registeredBlock);
      return registeredBlock;
   }
}
