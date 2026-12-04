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

public final class HkMosaicTiles {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "hk_mosaic_tile");
   private static boolean registered;
   private static MosaicTileBlock block;
   private static BlockEntityType<MosaicTileBlockEntity> entityType;

   private HkMosaicTiles() {
   }

   public static MosaicTileBlock block() {
      return block;
   }

   public static BlockEntityType<MosaicTileBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = (MosaicTileBlock)Registry.register(BuiltInRegistries.BLOCK, ID, new MosaicTileBlock(settings()));
         Item item = (Item)Registry.register(BuiltInRegistries.ITEM, ID, new BlockItem(block, new Properties()));
         entityType = (BlockEntityType)Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(MosaicTileBlockEntity::new, new Block[]{block}).build());

         try {
            ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, RegionalTabs.MTR_HK_TAB_ID)).register((ModifyEntries)(entries) -> entries.method_45421(item));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] mosaic tile could not be added to the MTR HK tab", var2);
         }

         MosaicNet.register();
         LteLog.LOGGER.info("[lte] hk mosaic tile: {} (384 tintable tiles)", ID);
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties settings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GRAY).strength(1.5F, 6.0F).sound(SoundType.STONE);
   }
}
