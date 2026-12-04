package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents.ModifyEntries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;

public final class RegionalMachines {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation MTR_TICKET_ID = new ResourceLocation("mtrlte", "ticket_machine_mtr");
   private static MtrTicketMachineBlock ticket;
   private static Item ticketItem;
   private static boolean registered;

   private RegionalMachines() {
   }

   public static MtrTicketMachineBlock ticket() {
      return ticket;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         ticket = (MtrTicketMachineBlock)Registry.register(BuiltInRegistries.BLOCK, MTR_TICKET_ID, new MtrTicketMachineBlock(settings()));
         ticketItem = (Item)Registry.register(BuiltInRegistries.ITEM, MTR_TICKET_ID, new BlockItem(ticket, new Properties()));

         try {
            ItemGroupEvents.modifyEntriesEvent(ResourceKey.create(Registries.CREATIVE_MODE_TAB, RegionalTabs.MTR_HK_TAB_ID)).register((ModifyEntries)(entries) -> entries.method_45421(ticketItem));
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] mtr ticket machine: could not add the creative tab entry", var1);
         }

         LteLog.LOGGER.info("[lte] mtr ticket machine: {} (default ui={})", MTR_TICKET_ID, MtrTicketMachineBlock.defaultUi());
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties settings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(2.0F).sound(SoundType.METAL).noOcclusion();
   }
}
