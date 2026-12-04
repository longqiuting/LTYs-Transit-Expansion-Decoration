package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import dev.js.mtrheadlight.region.RegionalTabs;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Material;
import net.minecraft.world.level.material.MaterialColor;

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
         block = (MosaicTileBlock)Registry.register(Registry.BLOCK, ID, new MosaicTileBlock(settings()));
         Item item = (Item)Registry.register(Registry.ITEM, ID, new BlockItem(block, new Properties()));
         entityType = (BlockEntityType)Registry.register(Registry.BLOCK_ENTITY_TYPE, ID, FabricBlockEntityTypeBuilder.create(MosaicTileBlockEntity::new, new Block[]{block}).build());

         try {
            ItemGroupEvents.modifyEntriesEvent(RegionalTabs.MTR_HK_TAB_ID).register((entries) -> entries.add(item));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] mosaic tile could not be added to the MTR HK tab", var2);
         }

         MosaicNet.register();
         LteLog.LOGGER.info("[lte] hk mosaic tile: {} (384 tintable tiles)", ID);
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties settings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of(Material.STONE).color(MaterialColor.COLOR_LIGHT_GRAY).strength(1.5F, 6.0F).sound(SoundType.STONE);
   }
}
