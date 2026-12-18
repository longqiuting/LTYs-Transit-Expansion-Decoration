package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.machine.MachineConfigNet;
import dev.js.mtrheadlight.region.RegionalTabs;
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

public final class FuzhouMachines {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "fuzhou_ticket_machine");
   private static boolean registered;
   private static FuzhouMachineBlock block;
   private static Item item;
   private static BlockEntityType<FuzhouMachineBlockEntity> entityType;

   private FuzhouMachines() {
   }

   public static FuzhouMachineBlock block() {
      return block;
   }

   public static Item item() {
      return item;
   }

   public static BlockEntityType<FuzhouMachineBlockEntity> entityType() {
      return entityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         block = (FuzhouMachineBlock)Reg.block(ID, new FuzhouMachineBlock(machineSettings()));
         item = (Item)Reg.item(ID, new BlockItem(block, new Properties()));
         entityType = (BlockEntityType)Reg.blockEntityType(ID, FuzhouMachineBlockEntity::new, new Block[]{block});

         try {
            Reg.tabEntries(RegionalTabs.FUZHOU_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> entries.method_45421(item));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] fuzhou machine could not be added to its tab", var1);
         }

         MachineConfigNet.register();
         FuzhouMachineCopy.register();
         LteLog.LOGGER.info("[lte] fuzhou machine: {} (single block, HALF lower/upper)", ID);
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties machineSettings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(2.0F, 6.0F).noOcclusion().lightLevel((state) -> FuzhouMachineBlock.isUpper(state) ? 7 : 6).sound(SoundType.METAL);
   }
}
