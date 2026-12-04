package dev.js.mtrheadlight.xiamen.machine;
import dev.js.mtrheadlight.forge.platform.Reg;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ItemGroupEvents;
import dev.js.mtrheadlight.machine.MachineConfigNet;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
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

public final class XiamenMachines {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation TICKET_ID = new ResourceLocation("mtrlte", "ticket_machine_xiamen");
   public static final ResourceLocation BALANCE_ID = new ResourceLocation("mtrlte", "balance_machine_xiamen");
   public static final ResourceLocation BALANCE_ENTITY_ID = new ResourceLocation("mtrlte", "balance_machine");
   private static XiamenTicketMachineBlock ticket;
   private static XiamenBalanceMachineBlock balance;
   private static BlockEntityType<XiamenBalanceMachineBlockEntity> balanceEntityType;
   private static Item ticketItem;
   private static Item balanceItem;
   private static boolean registered;

   private XiamenMachines() {
   }

   public static XiamenTicketMachineBlock ticket() {
      return ticket;
   }

   public static XiamenBalanceMachineBlock balance() {
      return balance;
   }

   public static BlockEntityType<XiamenBalanceMachineBlockEntity> balanceEntityType() {
      return balanceEntityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         MachineConfigNet.register();
         ticket = Reg.block(TICKET_ID, new XiamenTicketMachineBlock(settings()));
         ticketItem = Reg.item(TICKET_ID, new BlockItem(ticket, new Properties()));
         balance = Reg.block(BALANCE_ID, new XiamenBalanceMachineBlock(settings()));
         balanceItem = Reg.item(BALANCE_ID, new BlockItem(balance, new Properties()));
         balanceEntityType = Reg.blockEntityType(BALANCE_ENTITY_ID, XiamenBalanceMachineBlockEntity::new, balance);

         try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, (entries) -> {
               entries.add(ticketItem);
               entries.add(balanceItem);
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] ticket machines: could not add the creative tab entries", var1);
         }

         LteLog.LOGGER.info("[lte] ticket machines: {} (default ui={}) / {}", new Object[]{TICKET_ID, XiamenTicketMachineBlock.defaultUi(), BALANCE_ID});
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties settings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of(Material.METAL).color(MaterialColor.METAL).requiresCorrectToolForDrops().strength(2.0F).sound(SoundType.METAL).noOcclusion();
   }
}
