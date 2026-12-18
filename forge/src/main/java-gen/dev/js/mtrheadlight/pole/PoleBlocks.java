package dev.js.mtrheadlight.pole;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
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
import dev.js.mtrheadlight.forge.platform.Reg;

public final class PoleBlocks {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation BOTTOM_ID = new ResourceLocation("mtrlte", "amtr_pole_bottom");
   public static final ResourceLocation MIDDLE_ID = new ResourceLocation("mtrlte", "amtr_pole_middle");
   private static AmtrPoleBottomBlock bottom;
   private static Block middle;
   private static Item bottomItem;
   private static Item middleItem;
   private static BlockEntityType<AmtrPoleBottomBlockEntity> bottomEntityType;
   private static boolean registered;

   private PoleBlocks() {
   }

   public static AmtrPoleBottomBlock bottom() {
      return bottom;
   }

   public static Block middle() {
      return middle;
   }

   public static Item bottomItem() {
      return bottomItem;
   }

   public static Item middleItem() {
      return middleItem;
   }

   public static BlockEntityType<AmtrPoleBottomBlockEntity> bottomEntityType() {
      return bottomEntityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         bottom = (AmtrPoleBottomBlock)Reg.block(BOTTOM_ID, new AmtrPoleBottomBlock(poleSettings()));
         middle = (Block)Reg.block(MIDDLE_ID, new Block(poleSettings()));
         bottomItem = (Item)Reg.item(BOTTOM_ID, new AmtrPoleBottomItem(bottom, new Properties()));
         middleItem = (Item)Reg.item(MIDDLE_ID, new BlockItem(middle, new Properties()));
         bottomEntityType = (BlockEntityType)Reg.blockEntityType(BOTTOM_ID, AmtrPoleBottomBlockEntity::new, new Block[]{bottom});
         PoleNet.register();

         try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> {
               entries.method_45421(bottomItem);
               entries.method_45421(middleItem);
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] pole blocks could not be added to the generic decor tab", var1);
         }

         LteLog.LOGGER.info("[lte] pole: {} / {}", BOTTOM_ID, MIDDLE_ID);
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties poleSettings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).requiresCorrectToolForDrops().strength(1.5F, 6.0F).sound(SoundType.STONE);
   }
}
