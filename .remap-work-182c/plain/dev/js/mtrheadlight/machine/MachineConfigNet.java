package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class MachineConfigNet {
   public static final ResourceLocation CHANNEL_OPEN = new ResourceLocation("mtrlte", "machine_config_open");
   public static final ResourceLocation CHANNEL_SAVE = new ResourceLocation("mtrlte", "machine_config_save");
   private static boolean registered;

   private MachineConfigNet() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_SAVE, (server, player, handler, buf, responseSender) -> {
               BlockPos pos = buf.readBlockPos();
               int mode = buf.readVarInt();
               int source = buf.readVarInt();
               int custom = buf.readInt();
               int line = buf.readInt();
               String text = buf.readUtf(128);
               boolean scroll = buf.readBoolean();
               server.execute(() -> apply(player, pos, new MachineConfig(mode, source, custom, line, text, scroll, 0)));
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] machine config channel unavailable", var1);
         }

      }
   }

   public static int capabilitiesOf(BlockState state) {
      return state.getBlock() instanceof XiamenTicketMachineBlock ? 1 : 0;
   }

   public static void open(ServerPlayer player, BlockPos pos) {
      BlockState state = player.getLevel().getBlockState(pos);

      try {
         BlockEntity entity = player.getLevel().getBlockEntity(pos);
         MachineConfig config;
         if (entity instanceof MachineConfigurable) {
            MachineConfigurable configurable = (MachineConfigurable)entity;
            config = configurable.machineConfig();
         } else {
            Block var7 = state.getBlock();
            if (!(var7 instanceof XiamenTicketMachineBlock)) {
               return;
            }

            XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)var7;
            config = new MachineConfig(machine.uiOf(state).ordinal(), 0, 16777215, 16777215, "\u6b63\u5e38\u670d\u52a1", true, 1);
         }

         FriendlyByteBuf buf = PacketByteBufs.create();
         buf.writeBlockPos(pos);
         buf.writeVarInt(config.mode());
         buf.writeVarInt(config.colorSource());
         buf.writeInt(config.custom());
         buf.writeInt(config.line());
         buf.writeUtf(config.text(), 128);
         buf.writeBoolean(config.scroll());
         buf.writeVarInt(config.caps());
         ServerPlayNetworking.send(player, CHANNEL_OPEN, buf);
      } catch (Throwable var8) {
         LteLog.LOGGER.warn("[lte] machine config panel could not open at {}", pos, var8);
      }

   }

   private static void apply(ServerPlayer player, BlockPos pos, MachineConfig config) {
      BlockState state = player.getLevel().getBlockState(pos);
      BlockEntity entity = player.getLevel().getBlockEntity(pos);
      if (entity instanceof MachineConfigurable) {
         MachineConfigurable configurable = (MachineConfigurable)entity;
         configurable.applyMachineConfig(config.normalized());
      } else {
         Block mode = state.getBlock();
         if (mode instanceof XiamenTicketMachineBlock) {
            XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)mode;
            int mode = config.normalized().mode();
            XiamenTicketMachineBlock.TicketUi[] values = XiamenTicketMachineBlock.TicketUi.values();
            BlockState target = (BlockState)state.setValue(XiamenTicketMachineBlock.UI, values[mode]);
            player.getLevel().setBlock(pos, target, 3);
            BlockPos other = pos.above();
            BlockState otherState = player.getLevel().getBlockState(other);
            if (otherState.getBlock() == state.getBlock() && otherState.hasProperty(XiamenTicketMachineBlock.UI)) {
               player.getLevel().setBlock(other, (BlockState)otherState.setValue(XiamenTicketMachineBlock.UI, values[mode]), 3);
            }
         }

      }
   }
}
