package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.machine.MachineConfigNet;
import dev.js.mtrheadlight.xiamen.XiamenObjects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import dev.js.mtrheadlight.forge.platform.Reg;
import dev.js.mtrheadlight.forge.platform.ServerEvents;

public final class XiamenMachines {
   public static final String NAMESPACE = "mtrlte";
   public static final ResourceLocation TICKET_ID = new ResourceLocation("mtrlte", "ticket_machine_xiamen");
   public static final ResourceLocation BALANCE_ID = new ResourceLocation("mtrlte", "balance_machine_xiamen");
   public static final ResourceLocation BALANCE_ENTITY_ID = new ResourceLocation("mtrlte", "balance_machine");
   public static final ResourceLocation TICKET_ENTITY_ID = new ResourceLocation("mtrlte", "ticket_machine_xiamen");
   private static XiamenTicketMachineBlock ticket;
   private static XiamenBalanceMachineBlock balance;
   private static BlockEntityType<XiamenTicketMachineBlockEntity> ticketEntityType;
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

   public static BlockEntityType<XiamenTicketMachineBlockEntity> ticketEntityType() {
      return ticketEntityType;
   }

   public static void register() {
      if (!registered) {
         registered = true;
         MachineConfigNet.register();
         ticket = (XiamenTicketMachineBlock)Reg.block(TICKET_ID, new XiamenTicketMachineBlock(settings()));
         ticketItem = (Item)Reg.item(TICKET_ID, new BlockItem(ticket, new Properties()));
         balance = (XiamenBalanceMachineBlock)Reg.block(BALANCE_ID, new XiamenBalanceMachineBlock(settings()));
         balanceItem = (Item)Reg.item(BALANCE_ID, new BlockItem(balance, new Properties()));
         balanceEntityType = (BlockEntityType)Reg.blockEntityType(BALANCE_ENTITY_ID, XiamenBalanceMachineBlockEntity::new, new Block[]{balance});
         ticketEntityType = (BlockEntityType)Reg.blockEntityType(TICKET_ENTITY_ID, XiamenTicketMachineBlockEntity::new, new Block[]{ticket});

         try {
            ServerEvents.worldTick((world) -> {
               if (world.getGameTime() % 40L == 0L) {
                  for(ServerPlayer player : world.players()) {
                     BlockPos boxMin = player.blockPosition().offset(-16, -4, -16);
                     BlockPos boxMax = player.blockPosition().offset(16, 12, 16);

                     for(BlockPos p : BlockPos.betweenClosed(boxMin, boxMax)) {
                        BlockState s = world.getBlockState(p);
                        Block patt0$temp = s.getBlock();
                        if (patt0$temp instanceof XiamenTicketMachineBlock) {
                           XiamenTicketMachineBlock block = (XiamenTicketMachineBlock)patt0$temp;
                           if (block.hasLedScreen() && world.getChunk(p).getBlockEntity(p) == null) {
                              BlockEntity be = block.newBlockEntity(p, s);
                              if (be != null) {
                                 world.setBlockEntity(be);
                                 world.sendBlockUpdated(p, s, s, 3);
                              }
                           }
                        }
                     }
                  }

               }
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] ticket machines: could not install the legacy block-entity migration", var2);
         }

         try {
            Reg.tabEntries(XiamenObjects.CORE_TAB_ID, (Reg.TabEntriesConsumer)(entries) -> {
               entries.method_45421(ticketItem);
               entries.method_45421(balanceItem);
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] ticket machines: could not add the creative tab entries", var1);
         }

         LteLog.LOGGER.info("[lte] ticket machines: {} (default ui={}) / {}", new Object[]{TICKET_ID, XiamenTicketMachineBlock.defaultUi(), BALANCE_ID});
      }
   }

   private static net.minecraft.world.level.block.state.BlockBehaviour.Properties settings() {
      return net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(MapColor.METAL).requiresCorrectToolForDrops().strength(2.0F).sound(SoundType.METAL).noOcclusion();
   }
}
