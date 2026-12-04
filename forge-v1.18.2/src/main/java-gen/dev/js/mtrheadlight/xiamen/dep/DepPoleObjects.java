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

public final class DepPoleObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final String ID = "dep_pole";
   public static final String MODEL = "dep_pole";
   public static final ResourceLocation IDENTIFIER = new ResourceLocation("mtrlte", "dep_pole");
   private static DepPoleBlock block;
   private static Item item;
   private static BlockEntityType<DepPoleBlockEntity> entityType;
   private static boolean registered;

   private DepPoleObjects() {
   }

   public static DepPoleBlock block() {
      return block;
   }

   public static Item item() {
      return item;
   }

   public static BlockEntityType<DepPoleBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = (DepPoleBlock)Reg.block(IDENTIFIER, new DepPoleBlock());
         item = (Item)Reg.item(IDENTIFIER, new BlockItem(block, new Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(IDENTIFIER, DepPoleBlockEntity::new, block);

         try {
            ItemGroupEvents.modifyEntriesEvent(XiamenObjects.GENERIC_DECOR_TAB_ID).register((entries) -> entries.add(item));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] dep pole: could not add the creative tab entry", var1);
         }

         LteLog.LOGGER.info("[lte] dep pole: block={} be={} model={}", new Object[]{IDENTIFIER, IDENTIFIER, "rawmodels/dep_pole.json"});
      }
   }
}
