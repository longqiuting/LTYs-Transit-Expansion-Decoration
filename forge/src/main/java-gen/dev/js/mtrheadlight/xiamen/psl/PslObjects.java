package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import dev.js.mtrheadlight.forge.platform.Reg;

public final class PslObjects {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "xiamen_psl");
   private static boolean registered;
   private static boolean clientRegistered;
   private static PslBlock block;
   private static BlockEntityType<PslBlockEntity> entityType;
   private static int clientReapply;

   private PslObjects() {
   }

   public static PslBlock block() {
      return block;
   }

   public static BlockEntityType<PslBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = (PslBlock)Reg.block(ID, new PslBlock(Properties.of().mapColor(MapColor.METAL).strength(2.0F, 6.0F).noOcclusion().sound(SoundType.METAL)));
         Item item = (Item)Reg.item(ID, new BlockItem(block, new net.minecraft.world.item.Item.Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(ID, PslBlockEntity::new, new Block[]{block});

         try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> entries.method_45421(item));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] psl could not be added to the Xiamen tab", var2);
         }

         PslNet.register();
         LteLog.LOGGER.info("[lte] xiamen psl: {}", ID);
      }
   }

   public static void registerClient() {
      PslClient.registerClient();
   }
}
