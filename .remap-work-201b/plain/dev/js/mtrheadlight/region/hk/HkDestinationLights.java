package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.region.RegionalTabs;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.ModifyEntries;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;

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
         block = (HkDestinationLightBlock)Registry.register(BuiltInRegistries.BLOCK, ID, new HkDestinationLightBlock(settings()));
         item = (Item)Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(block, new Properties()));
         fullBlock = (HkDestinationLightFullBlock)Registry.register(BuiltInRegistries.BLOCK, FULL_ID, new HkDestinationLightFullBlock(settings()));
         Item fullItem = (Item)Registry.register(BuiltInRegistries.ITEM, FULL_ID, new BlockItem(fullBlock, new Properties()));
         entityType = (BlockEntityType)Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(HkDestinationLightBlockEntity::new, new Block[]{block, fullBlock}).build());

         try {
            ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, RegionalTabs.MTR_HK_TAB_ID)).register((ModifyEntries)(entries) -> entries.method_45421(item));
            ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, RegionalTabs.MTR_HK_TAB_ID)).register((ModifyEntries)(entries) -> entries.method_45421(fullItem));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] destination light could not be added to the MTR HK tab", var2);
         }

         LteLog.LOGGER.info("[lte] hk destination light: {} + {} (strip / full block)", ID, FULL_ID);
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties settings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.0F, 3.0F).noOcclusion().lightLevel((state) -> 9).sound(SoundType.METAL);
   }
}
