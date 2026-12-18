package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.region.MtrTicketMachineBlock;
import dev.js.mtrheadlight.region.fuzhou.FuzhouMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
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
            Net.registerServer(CHANNEL_SAVE, (server, player, buf) -> {
               BlockPos pos = buf.readBlockPos();
               int mode = buf.readVarInt();
               int source = buf.readVarInt();
               int custom = buf.readInt();
               int line = buf.readInt();
               int textColor = buf.readInt();
               String text = buf.readUtf(256);
               int displayMode = buf.readVarInt();
               int fitMode = buf.readVarInt();
               int align = buf.readVarInt();
               long stationId = buf.readLong();
               int stationColor = buf.readInt();
               long lineId = buf.readLong();
               boolean locked = buf.readBoolean();
               server.execute(() -> apply(player, pos, new MachineConfig(mode, source, custom, line, textColor, text, displayMode, align, fitMode, 0, stationId, stationColor, lineId), locked));
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] machine config channel unavailable", var1);
         }

      }
   }

   public static int capabilitiesOf(BlockState state) {
      Block var2 = state.getBlock();
      if (var2 instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)var2;
         return machine.hasLedScreen() ? 5 : 1;
      } else {
         return 0;
      }
   }

   private static int kindOf(BlockState state) {
      if (state.getBlock() instanceof FuzhouMachineBlock) {
         return 1;
      } else {
         return state.getBlock() instanceof MtrTicketMachineBlock ? 2 : 0;
      }
   }

   public static void open(ServerPlayer player, BlockPos pos) {
      BlockState state = player.level().getBlockState(pos);

      try {
         BlockEntity entity = player.level().getBlockEntity(pos);
         MachineConfig config;
         if (entity instanceof MachineConfigurable) {
            MachineConfigurable configurable = (MachineConfigurable)entity;
            config = configurable.machineConfig();
         } else {
            Block buf = state.getBlock();
            if (!(buf instanceof XiamenTicketMachineBlock)) {
               return;
            }

            XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)buf;
            config = new MachineConfig(machine.uiOf(state).ordinal(), 0, 16777215, 16777215, machine.defaultTextColor(), machine.hasLedScreen() ? machine.defaultScreenText() : "\u6b63\u5e38\u670d\u52a1", machine.hasLedScreen() ? machine.defaultDisplayMode() : 0, 1, 0, capabilitiesOf(state));
         }

         boolean var10000;
         label37: {
            if (entity instanceof MachineConfigurable) {
               MachineConfigurable configurable = (MachineConfigurable)entity;
               if (configurable.machineConfigured()) {
                  var10000 = true;
                  break label37;
               }
            }

            var10000 = false;
         }

         boolean configured = var10000;
         FriendlyByteBuf buf = Net.buf();
         buf.writeBlockPos(pos);
         buf.writeVarInt(config.mode());
         buf.writeVarInt(config.colorSource());
         buf.writeInt(config.custom());
         buf.writeInt(config.line());
         buf.writeInt(config.textColor());
         buf.writeUtf(config.text(), 256);
         buf.writeVarInt(config.displayMode());
         buf.writeVarInt(config.fitMode());
         buf.writeVarInt(config.align());
         buf.writeVarInt(config.caps());
         buf.writeLong(config.stationId());
         buf.writeInt(config.stationColor());
         buf.writeLong(config.lineId());
         buf.writeVarInt(kindOf(state));
         buf.writeBoolean(configured);
         Net.send(player, CHANNEL_OPEN, buf);
      } catch (Throwable var8) {
         LteLog.LOGGER.warn("[lte] machine config panel could not open at {}", pos, var8);
      }

   }

   private static void apply(ServerPlayer player, BlockPos pos, MachineConfig config, boolean locked) {
      BlockState state = player.level().getBlockState(pos);
      BlockEntity entity = player.level().getBlockEntity(pos);
      if (entity instanceof MachineConfigurable) {
         MachineConfigurable configurable = (MachineConfigurable)entity;
         if (locked) {
            configurable.applyMachineMode(config.normalized().mode());
         } else {
            configurable.applyMachineConfig(config.normalized());
         }

      } else {
         Block mode = state.getBlock();
         if (mode instanceof XiamenTicketMachineBlock) {
            XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)mode;
            int modeLted = config.normalized().mode();
            XiamenTicketMachineBlock.TicketUi[] values = XiamenTicketMachineBlock.TicketUi.values();
            BlockState target = (BlockState)state.setValue(XiamenTicketMachineBlock.UI, values[modeLted]);
            player.level().setBlock(pos, target, 3);
            BlockPos other = pos.above();
            BlockState otherState = player.level().getBlockState(other);
            if (otherState.getBlock() == state.getBlock() && otherState.hasProperty(XiamenTicketMachineBlock.UI)) {
               player.level().setBlock(other, (BlockState)otherState.setValue(XiamenTicketMachineBlock.UI, values[modeLted]), 3);
            }
         }

      }
   }
}
