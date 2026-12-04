package dev.js.mtrheadlight.xiamen.dep;
import dev.js.mtrheadlight.forge.platform.Reg;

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

public final class DepOnWallObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final String ID = "dep_on_wall";
   public static final ResourceLocation IDENTIFIER = new ResourceLocation("mtrlte", "dep_on_wall");
   private static DepOnWallBlock block;
   private static Item item;
   private static BlockEntityType<DepOnWallBlockEntity> entityType;
   private static boolean registered;

   private DepOnWallObjects() {
   }

   public static DepOnWallBlock block() {
      return block;
   }

   public static Item item() {
      return item;
   }

   public static BlockEntityType<DepOnWallBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = Reg.block(IDENTIFIER, new DepOnWallBlock());
         item = Reg.item(IDENTIFIER, new BlockItem(block, new Properties()));
         entityType = Reg.blockEntityType(IDENTIFIER, DepOnWallBlockEntity::new, block);

         try {
            Reg.tabEntries(XiamenObjects.GENERIC_DECOR_TAB_ID, (entries) -> entries.add(item));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] dep on wall: could not add the creative tab entry", var1);
         }

         LteLog.LOGGER.info("[lte] dep on wall: block={} be={}", IDENTIFIER, IDENTIFIER);
      }
   }
}
