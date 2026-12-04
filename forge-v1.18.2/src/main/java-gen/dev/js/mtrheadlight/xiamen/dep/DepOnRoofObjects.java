package dev.js.mtrheadlight.xiamen.dep;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import dev.js.mtrheadlight.forge.platform.Reg;

public final class DepOnRoofObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final String ID = "dep_on_roof";
   public static final ResourceLocation IDENTIFIER = new ResourceLocation("mtrlte", "dep_on_roof");
   private static DepOnRoofBlock block;
   private static Item item;
   private static BlockEntityType<DepOnRoofBlockEntity> entityType;
   private static boolean registered;

   private DepOnRoofObjects() {
   }

   public static DepOnRoofBlock block() {
      return block;
   }

   public static Item item() {
      return item;
   }

   public static BlockEntityType<DepOnRoofBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = (DepOnRoofBlock)Reg.block(IDENTIFIER, new DepOnRoofBlock());
         item = (Item)Reg.item(IDENTIFIER, new BlockItem(block, new Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(IDENTIFIER, DepOnRoofBlockEntity::new, block);

         try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.GENERIC_DECOR_TAB_ID).register((entries) -> entries.add(item));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] dep on roof: could not add the creative tab entry", var1);
         }

         LteLog.LOGGER.info("[lte] dep on roof: block={} be={}", IDENTIFIER, IDENTIFIER);
      }
   }
}
