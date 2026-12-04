package dev.js.mtrheadlight.xiamen.sign;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.region.RegionalTabs;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

public final class WallSignObjects {
   public static final String NAMESPACE = "mtrlte";
   private static final List<WallSignObjects.Entry> ENTRIES = new ArrayList();
   private static BlockEntityType<WallSignBlockEntity> entityType;
   private static boolean registered;

   private WallSignObjects() {
   }

   public static List<WallSignBlock> blocks() {
      List<WallSignBlock> out = new ArrayList(ENTRIES.size());

      for(WallSignObjects.Entry entry : ENTRIES) {
         out.add(entry.block());
      }

      return out;
   }

   public static List<WallSignObjects.Entry> entries() {
      return ENTRIES;
   }

   public static BlockEntityType<WallSignBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         WallSignObjects.Entry xiamen = add("wall_sign_xiamen", "xiamen_logo", XiamenObjects.CORE_TAB_ID);
         WallSignObjects.Entry jiaomei = add("wall_sign_jiaomei", "jiaomei_logo", XiamenObjects.CORE_TAB_ID);
         WallSignObjects.Entry lte = add("wall_sign_lte", "lte_logo", XiamenObjects.GENERIC_DECOR_TAB_ID);
         WallSignObjects.Entry fuzhou = add("wall_sign_fuzhou", "fuzhou_logo", RegionalTabs.FUZHOU_TAB_ID);
         WallSignObjects.Entry shenzhen = add("wall_sign_shenzhen", "shenzhen_logo", RegionalTabs.SHENZHEN_TAB_ID);
         WallSignObjects.Entry mtrHk = add("wall_sign_mtr_hk", "mtr_hk_logo", RegionalTabs.MTR_HK_TAB_ID);
         WallSignObjects.Entry shenzhenNew = add("wall_sign_shenzhen_new", "shenzhen_new_logo", RegionalTabs.SHENZHEN_TAB_ID);
         WallSignObjects.Entry mtrCorp = add("wall_sign_mtr_corp", "mtr_corp_logo", RegionalTabs.MTR_HK_TAB_ID);
         WallSignObjects.Entry kcr = add("wall_sign_kcr", "kcr_logo", RegionalTabs.MTR_HK_TAB_ID);

         try {
            entityType = (BlockEntityType)Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, new ResourceLocation("mtrlte", "wall_sign_xiamen"), FabricBlockEntityTypeBuilder.create(WallSignBlockEntity::new, new Block[]{xiamen.block(), jiaomei.block(), lte.block(), fuzhou.block(), shenzhen.block(), mtrHk.block(), shenzhenNew.block(), mtrCorp.block(), kcr.block()}).build());
         } catch (Throwable var13) {
            LteLog.LOGGER.error("[lte] wall sign: could not register the block entity type", var13);
         }

         for(WallSignObjects.Entry entry : ENTRIES) {
            try {
               ResourceLocation tab = entry.tab();
               ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, tab)).register((ModifyEntries)(entries) -> entries.method_45421(entry.item()));
            } catch (Throwable var12) {
               LteLog.LOGGER.warn("[lte] wall sign: could not add the creative tab entry for {}", entry.id(), var12);
            }
         }

         for(WallSignObjects.Entry entry : ENTRIES) {
            LteLog.LOGGER.info("[lte] wall sign: {} (logo={}, tab={})", new Object[]{entry.id(), entry.logo(), entry.tab()});
         }

      }
   }

   private static WallSignObjects.Entry add(String id, String logo, ResourceLocation tab) {
      ResourceLocation identifier = new ResourceLocation("mtrlte", id);
      WallSignBlock block = new WallSignBlock(Properties.of().requiresCorrectToolForDrops().strength(2.0F).noOcclusion(), logo);
      Registry.register(BuiltInRegistries.BLOCK, identifier, block);
      Item item = (Item)Registry.register(BuiltInRegistries.ITEM, identifier, new BlockItem(block, new net.minecraft.world.item.Item.Properties()));
      WallSignObjects.Entry entry = new WallSignObjects.Entry(id, logo, tab, block, item);
      ENTRIES.add(entry);
      return entry;
   }

   public static record Entry(String id, String logo, ResourceLocation tab, WallSignBlock block, Item item) {
   }
}
