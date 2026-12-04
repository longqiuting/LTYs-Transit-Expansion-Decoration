package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.TabIcons;
import dev.js.mtrheadlight.region.RegionalTabs;
import dev.js.mtrheadlight.server.RegistrySelfCheck;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.ModifyEntries;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CreativeModeTab.Output;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;

public final class XiamenObjects {
   public static final String NAMESPACE = "mtrlte";
   private static final String PSD_DOOR = "psd_door_";
   private static final String PSD_GLASS = "psd_glass_";
   private static final String PSD_END = "psd_end_";
   private static final String PSD_TOP = "psd_top_";
   private static final String APG_DOOR = "apg_door_";
   private static final String APG_GLASS = "apg_glass_";
   private static final String APG_END = "apg_end_";
   public static final ResourceLocation LOGO_ID = new ResourceLocation("mtrlte", "xiamen_logo");
   public static final ResourceLocation PSD_DOOR_BE_ID = new ResourceLocation("mtrlte", "psd_door_");
   public static final ResourceLocation PSD_TOP_BE_ID = new ResourceLocation("mtrlte", "psd_top_");
   public static final ResourceLocation APG_DOOR_BE_ID = new ResourceLocation("mtrlte", "apg_door_");
   public static final ResourceLocation APG_GLASS_BE_ID = new ResourceLocation("mtrlte", "apg_glass_");
   public static final ResourceLocation CORE_TAB_ID = new ResourceLocation("mtrlte", "core");
   public static final ResourceLocation GENERIC_DECOR_TAB_ID = new ResourceLocation("mtrlte", "generic_decor");
   public static final ResourceLocation PLAIN_APG_GLASS_ID = new ResourceLocation("mtrlte", "apg_glass_shenzhen_plain");
   private static final Map<XiamenLine, XiamenObjects.LineSet> SETS = new EnumMap(XiamenLine.class);
   private static XiamenLogoBlock logo;
   private static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenPSDDoor> psdDoorEntityType;
   private static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenPSDTop> psdTopEntityType;
   private static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenAPGDoor> apgDoorEntityType;
   private static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenAPGGlass> apgGlassEntityType;
   private static XiamenPsdBlocks.ApgGlass plainApgGlass;
   private static Item plainApgGlassItem;
   private static boolean registered;

   private XiamenObjects() {
   }

   public static XiamenObjects.LineSet set(XiamenLine line) {
      return (XiamenObjects.LineSet)SETS.get(line == null ? XiamenLine.L1 : line);
   }

   public static XiamenLine lineOf(Block block) {
      XiamenLine var10000;
      if (block instanceof XiamenPsdBlocks.LineAware) {
         XiamenPsdBlocks.LineAware aware = (XiamenPsdBlocks.LineAware)block;
         var10000 = aware.line();
      } else {
         var10000 = XiamenLine.L1;
      }

      return var10000;
   }

   public static String textureVariantOf(Block block) {
      return lineOf(block).textureVariant();
   }

   public static XiamenPsdBlocks.Door psdDoor() {
      return set(XiamenLine.L1).door;
   }

   public static XiamenPsdBlocks.Glass psdGlass() {
      return set(XiamenLine.L1).glass;
   }

   public static XiamenPsdBlocks.GlassEnd psdEnd() {
      return set(XiamenLine.L1).end;
   }

   public static XiamenPsdBlocks.Top psdTop() {
      return set(XiamenLine.L1).top;
   }

   public static XiamenPsdBlocks.ApgDoor apgDoor() {
      return set(XiamenLine.L1).apgDoor;
   }

   public static XiamenPsdBlocks.ApgGlass apgGlass() {
      return set(XiamenLine.L1).apgGlass;
   }

   public static XiamenPsdBlocks.ApgEnd apgEnd() {
      return set(XiamenLine.L1).apgEnd;
   }

   public static Item psdDoorItem() {
      return set(XiamenLine.L1).doorItem;
   }

   public static Item psdGlassItem() {
      return set(XiamenLine.L1).glassItem;
   }

   public static Item psdEndItem() {
      return set(XiamenLine.L1).endItem;
   }

   public static Item apgDoorItem() {
      return set(XiamenLine.L1).apgDoorItem;
   }

   public static Item apgGlassItem() {
      return set(XiamenLine.L1).apgGlassItem;
   }

   public static Item apgEndItem() {
      return set(XiamenLine.L1).apgEndItem;
   }

   public static XiamenLogoBlock logo() {
      return logo;
   }

   public static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenPSDDoor> psdDoorEntityType() {
      return psdDoorEntityType;
   }

   public static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenPSDTop> psdTopEntityType() {
      return psdTopEntityType;
   }

   public static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenAPGDoor> apgDoorEntityType() {
      return apgDoorEntityType;
   }

   public static BlockEntityType<XiamenPsdBlocks.TileEntityXiamenAPGGlass> apgGlassEntityType() {
      return apgGlassEntityType;
   }

   public static XiamenPsdBlocks.ApgGlass plainApgGlass() {
      return plainApgGlass;
   }

   public static Item plainApgGlassItem() {
      return plainApgGlassItem;
   }

   public static void register() {
      if (!registered) {
         registered = true;

         for(XiamenLine line : XiamenLine.values()) {
            try {
               register(line);
            } catch (Throwable var6) {
               LteLog.LOGGER.error("[lte] xiamen {} psd set failed to register - skipping that line", line, var6);
               RegistrySelfCheck.purgePending("xiamen " + String.valueOf(line));
            }
         }

         logo = registerLogo(LOGO_ID);
         registerShenzhenPlainGlass();
         psdDoorEntityType = (BlockEntityType)Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, PSD_DOOR_BE_ID, FabricBlockEntityTypeBuilder.create(XiamenPsdBlocks.TileEntityXiamenPSDDoor::new, blocksOf((s) -> s.door)).build());
         psdTopEntityType = (BlockEntityType)Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, PSD_TOP_BE_ID, FabricBlockEntityTypeBuilder.create(XiamenPsdBlocks.TileEntityXiamenPSDTop::new, blocksOf((s) -> s.top)).build());
         apgDoorEntityType = (BlockEntityType)Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, APG_DOOR_BE_ID, FabricBlockEntityTypeBuilder.create(XiamenPsdBlocks.TileEntityXiamenAPGDoor::new, blocksOf((s) -> s.apgDoor)).build());
         apgGlassEntityType = (BlockEntityType)Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, APG_GLASS_BE_ID, FabricBlockEntityTypeBuilder.create(XiamenPsdBlocks.TileEntityXiamenAPGGlass::new, apgGlassBlocks()).build());
         TabIcons.register();
         Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, CORE_TAB_ID, FabricItemGroup.builder().title(Component.translatable("itemGroup.mtrlte.core")).icon(() -> new ItemStack(TabIcons.core())).build());
         Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, GENERIC_DECOR_TAB_ID, FabricItemGroup.builder().title(Component.translatable("itemGroup.mtrlte.generic_decor")).icon(() -> new ItemStack((ItemLike)BuiltInRegistries.ITEM.get(new ResourceLocation("mtrlte", "eyecandy_shared_bike_luotianyi")))).build());
         ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, CORE_TAB_ID)).register((ModifyEntries)(entries) -> {
            entries.method_45421(logo);

            for(XiamenLine line : XiamenLine.values()) {
               if ("xiamen".equals(line.brand)) {
                  addSet(entries, set(line));
               }
            }

         });

         try {
            ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, RegionalTabs.SHENZHEN_TAB_ID)).register((ModifyEntries)(entries) -> addSet(entries, set(XiamenLine.SZ)));
         } catch (Throwable var5) {
            LteLog.LOGGER.warn("[lte] shenzhen psd: could not add to the Shenzhen tab", var5);
         }

         for(XiamenLine line : XiamenLine.values()) {
            XiamenObjects.LineSet set = set(line);
            LteLog.LOGGER.info("[lte] xiamen {} psd: {} / {} / {} / {} | apg: {} / {} / {}", new Object[]{line, set.doorId, set.glassId, set.endId, set.topId, set.apgDoorId, set.apgGlassId, set.apgEndId});
         }

      }
   }

   private static void addSet(Output entries, XiamenObjects.LineSet set) {
      entries.accept(set.door);
      entries.accept(set.glass);
      entries.accept(set.end);
      entries.accept(set.apgDoor);
      entries.accept(set.apgGlass);
      if (set.line == XiamenLine.SZ && plainApgGlass != null) {
         entries.accept(plainApgGlass);
      }

      entries.accept(set.apgEnd);
   }

   private static void registerShenzhenPlainGlass() {
      try {
         plainApgGlass = new XiamenPsdBlocks.ApgGlass(XiamenLine.SZ, true);
         Registry.register(BuiltInRegistries.BLOCK, PLAIN_APG_GLASS_ID, plainApgGlass);
         plainApgGlassItem = (Item)Registry.register(BuiltInRegistries.ITEM, PLAIN_APG_GLASS_ID, new PsdAPGItem(plainApgGlass, PsdAPGItem.Kind.APG_GLASS, new Properties()));
         LteLog.LOGGER.info("[lte] shenzhen plain apg glass: {}", PLAIN_APG_GLASS_ID);
      } catch (Throwable var1) {
         plainApgGlass = null;
         plainApgGlassItem = null;
         RegistrySelfCheck.purgePending("shenzhen plain apg glass");
         LteLog.LOGGER.error("[lte] shenzhen plain apg glass failed to register - skipping", var1);
      }

   }

   private static Block[] apgGlassBlocks() {
      Block[] normal = blocksOf((s) -> s.apgGlass);
      if (plainApgGlass == null) {
         return normal;
      } else {
         Block[] all = (Block[])Arrays.copyOf(normal, normal.length + 1);
         all[normal.length] = plainApgGlass;
         return all;
      }
   }

   private static Block[] blocksOf(Function<XiamenObjects.LineSet, Block> pick) {
      XiamenLine[] lines = XiamenLine.values();
      Block[] blocks = new Block[lines.length];

      for(int i = 0; i < lines.length; ++i) {
         blocks[i] = (Block)pick.apply(set(lines[i]));
      }

      return blocks;
   }

   private static void register(XiamenLine line) {
      XiamenObjects.LineSet set = set(line);
      set.door = new XiamenPsdBlocks.Door(line);
      Registry.register(BuiltInRegistries.BLOCK, set.doorId, set.door);
      set.doorItem = (Item)Registry.register(BuiltInRegistries.ITEM, set.doorId, new PsdAPGItem(set.door, PsdAPGItem.Kind.DOOR, new Properties()));
      set.glass = new XiamenPsdBlocks.Glass(line);
      Registry.register(BuiltInRegistries.BLOCK, set.glassId, set.glass);
      set.glassItem = (Item)Registry.register(BuiltInRegistries.ITEM, set.glassId, new PsdAPGItem(set.glass, PsdAPGItem.Kind.GLASS, new Properties()));
      set.end = new XiamenPsdBlocks.GlassEnd(line);
      Registry.register(BuiltInRegistries.BLOCK, set.endId, set.end);
      set.endItem = (Item)Registry.register(BuiltInRegistries.ITEM, set.endId, new PsdAPGItem(set.end, PsdAPGItem.Kind.END, new Properties()));
      set.top = new XiamenPsdBlocks.Top(line);
      Registry.register(BuiltInRegistries.BLOCK, set.topId, set.top);
      set.apgDoor = new XiamenPsdBlocks.ApgDoor(line);
      Registry.register(BuiltInRegistries.BLOCK, set.apgDoorId, set.apgDoor);
      set.apgDoorItem = (Item)Registry.register(BuiltInRegistries.ITEM, set.apgDoorId, new PsdAPGItem(set.apgDoor, PsdAPGItem.Kind.APG_DOOR, new Properties()));
      set.apgGlass = new XiamenPsdBlocks.ApgGlass(line);
      Registry.register(BuiltInRegistries.BLOCK, set.apgGlassId, set.apgGlass);
      set.apgGlassItem = (Item)Registry.register(BuiltInRegistries.ITEM, set.apgGlassId, new PsdAPGItem(set.apgGlass, PsdAPGItem.Kind.APG_GLASS, new Properties()));
      set.apgEnd = new XiamenPsdBlocks.ApgEnd(line);
      Registry.register(BuiltInRegistries.BLOCK, set.apgEndId, set.apgEnd);
      set.apgEndItem = (Item)Registry.register(BuiltInRegistries.ITEM, set.apgEndId, new PsdAPGItem(set.apgEnd, PsdAPGItem.Kind.APG_END, new Properties()));
   }

   private static XiamenLogoBlock registerLogo(ResourceLocation id) {
      XiamenLogoBlock block = new XiamenLogoBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL).requiresCorrectToolForDrops().destroyTime(2.0F).lightLevel((state) -> 10));
      Registry.register(BuiltInRegistries.BLOCK, id, block);
      Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Properties()));
      return block;
   }

   public static CreativeModeTab tab() {
      return (CreativeModeTab)BuiltInRegistries.CREATIVE_MODE_TAB.get(CORE_TAB_ID);
   }

   static {
      for(XiamenLine line : XiamenLine.values()) {
         SETS.put(line, new XiamenObjects.LineSet(line));
      }

   }

   public static final class LineSet {
      public final XiamenLine line;
      public final ResourceLocation doorId;
      public final ResourceLocation glassId;
      public final ResourceLocation endId;
      public final ResourceLocation topId;
      public final ResourceLocation apgDoorId;
      public final ResourceLocation apgGlassId;
      public final ResourceLocation apgEndId;
      public XiamenPsdBlocks.Door door;
      public XiamenPsdBlocks.Glass glass;
      public XiamenPsdBlocks.GlassEnd end;
      public XiamenPsdBlocks.Top top;
      public XiamenPsdBlocks.ApgDoor apgDoor;
      public XiamenPsdBlocks.ApgGlass apgGlass;
      public XiamenPsdBlocks.ApgEnd apgEnd;
      public Item doorItem;
      public Item glassItem;
      public Item endItem;
      public Item apgDoorItem;
      public Item apgGlassItem;
      public Item apgEndItem;

      private LineSet(XiamenLine line) {
         this.line = line;
         this.doorId = new ResourceLocation("mtrlte", line.id("psd_door_"));
         this.glassId = new ResourceLocation("mtrlte", line.id("psd_glass_"));
         this.endId = new ResourceLocation("mtrlte", line.id("psd_end_"));
         this.topId = new ResourceLocation("mtrlte", line.id("psd_top_"));
         this.apgDoorId = new ResourceLocation("mtrlte", line.id("apg_door_"));
         this.apgGlassId = new ResourceLocation("mtrlte", line.id("apg_glass_"));
         this.apgEndId = new ResourceLocation("mtrlte", line.id("apg_end_"));
      }

      public Block[] blocks() {
         return new Block[]{this.door, this.glass, this.end, this.top, this.apgDoor, this.apgGlass, this.apgEnd};
      }
   }
}
