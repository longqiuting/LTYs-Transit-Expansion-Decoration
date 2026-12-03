package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import dev.js.mtrheadlight.region.RegionalTabs;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;
import dev.js.mtrheadlight.forge.platform.Reg;

public final class HkDestinationLights {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "hk_destination_light");
   public static final ResourceLocation FULL_ID = new ResourceLocation("mtrlte", "hk_destination_light_full");
   private static boolean registered;
   private static HkDestinationLightBlock block;
   private static HkDestinationLightFullBlock fullBlock;
   private static Item item;
   private static BlockEntityType<HkDestinationLightBlockEntity> entityType;

   private HkDestinationLights() {
   }

   public static HkDestinationLightBlock block() {
      return block;
   }

   public static BlockEntityType<HkDestinationLightBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = (HkDestinationLightBlock)Reg.block(ID, new HkDestinationLightBlock(settings()));
         item = (Item)Reg.item(ID, new BlockItem(block, new Item.Properties()));
         fullBlock = (HkDestinationLightFullBlock)Reg.block(FULL_ID, new HkDestinationLightFullBlock(settings()));
         Item fullItem = (Item)Reg.item(FULL_ID, new BlockItem(fullBlock, new Item.Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(ID, HkDestinationLightBlockEntity::new, block, fullBlock);

         try {
            ItemGroupEvents.modifyEntriesEvent(RegionalTabs.MTR_HK_TAB_ID).register((entries) -> entries.add(item));
            ItemGroupEvents.modifyEntriesEvent(RegionalTabs.MTR_HK_TAB_ID).register((entries) -> entries.add(fullItem));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] destination light could not be added to the MTR HK tab", var2);
         }

         LteLog.LOGGER.info("[lte] hk destination light: {} + {} (strip / full block)", ID, FULL_ID);
      }
   }

   private static BlockBehaviour.Properties settings() {
      return Properties.of(Material.METAL).color(MaterialColor.COLOR_BLACK).strength(1.0F, 3.0F).noOcclusion().lightLevel((state) -> 9).sound(SoundType.METAL);
   }
}
