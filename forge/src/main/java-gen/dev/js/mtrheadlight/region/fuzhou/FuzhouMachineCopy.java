package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlockEntity;
import java.util.ArrayList;
import java.util.List;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public final class FuzhouMachineCopy {
   public static final ResourceLocation CHANNEL_COPY = new ResourceLocation("mtrlte", "fuzhou_machine_copy");
   public static final String TAG_CONFIG = "MachineConfig";
   private static boolean registered;

   private FuzhouMachineCopy() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            Net.registerServer(CHANNEL_COPY, (server, player, buf) -> {
               BlockPos pos = buf.readBlockPos();
               server.execute(() -> copyToHeldItem(player, pos));
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] fuzhou machine copy channel unavailable", var1);
         }

      }
   }

   private static void copyToHeldItem(ServerPlayer player, BlockPos pos) {
      FuzhouMachineBlockEntity machine = null;

      for(BlockPos candidate : neighbours(player.level(), pos)) {
         BlockEntity var6 = player.level().getBlockEntity(candidate);
         if (var6 instanceof FuzhouMachineBlockEntity) {
            FuzhouMachineBlockEntity found = (FuzhouMachineBlockEntity)var6;
            machine = found;
            break;
         }
      }

      if (machine == null) {
         copyXiamenMachine(player, pos);
      } else {
         ItemStack stack;
         label19: {
            stack = player.getMainHandItem();
            Item var10 = stack.getItem();
            if (var10 instanceof BlockItem) {
               BlockItem item = (BlockItem)var10;
               if (item.getBlock() == FuzhouMachines.block()) {
                  break label19;
               }
            }

            stack = new ItemStack(FuzhouMachines.block());
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
         }

         CompoundTag config = new CompoundTag();
         config.putInt("Mode", machine.mode());
         config.putInt("Source", machine.colorSource());
         config.putInt("Custom", machine.customColor());
         config.putInt("Line", machine.lineColor());
         config.putInt("TextColor", machine.ledTextColor());
         config.putString("Text", machine.ledText());
         config.putBoolean("Scroll", machine.ledScroll());
         config.putInt("Align", machine.ledAlign());
         config.putInt("DisplayMode", machine.ledDisplayMode());
         config.putInt("Fit", machine.ledFitMode());
         stack.getOrCreateTag().put("MachineConfig", config);
         player.displayClientMessage(Component.translatable("message.mtrlte.mosaic.copied"), true);
      }
   }

   private static void copyXiamenMachine(ServerPlayer player, BlockPos pos) {
      for(BlockPos candidate : neighbours(player.level(), pos)) {
         BlockState state = player.level().getBlockState(candidate);
         Block stateBlock = state.getBlock();
         if (stateBlock instanceof XiamenTicketMachineBlock) {
            XiamenTicketMachineBlock block = (XiamenTicketMachineBlock)stateBlock;
            ItemStack stack = player.getMainHandItem();
            Item heldItem = stack.getItem();
            if (!(heldItem instanceof BlockItem) || ((BlockItem)heldItem).getBlock() != block) {
               stack = new ItemStack(block);
               player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }

            CompoundTag config = new CompoundTag();
            config.putInt("Mode", block.uiOf(state).ordinal());
            BlockEntity var9 = player.level().getBlockEntity(candidate);
            if (var9 instanceof XiamenTicketMachineBlockEntity) {
               XiamenTicketMachineBlockEntity machine = (XiamenTicketMachineBlockEntity)var9;
               if (machine.hasScreen()) {
                  config.putString("Text", machine.screenText());
                  config.putInt("TextColor", machine.screenTextColor());
                  config.putBoolean("Scroll", machine.screenScroll());
                  config.putInt("Align", machine.screenAlign());
                  config.putInt("DisplayMode", machine.screenDisplayMode());
                  config.putInt("Fit", machine.screenFitMode());
               }
            }

            stack.getOrCreateTag().put("MachineConfig", config);
            player.displayClientMessage(Component.translatable("message.mtrlte.mosaic.copied"), true);
            return;
         }
      }

   }

   private static List<BlockPos> neighbours(BlockGetter world, BlockPos pos) {
      Block block = world.getBlockState(pos).getBlock();
      List<BlockPos> out = new ArrayList();
      out.add(pos);

      for(Direction direction : Direction.values()) {
         BlockPos next = pos.relative(direction);
         if (world.getBlockState(next).getBlock() == block) {
            out.add(next);
         }
      }

      return out;
   }

   public static boolean tryCopy(Minecraft client) {
      if (client != null && client.player != null && client.level != null) {
         if (!Screen.hasControlDown()) {
            return false;
         } else {
            HitResult target = client.hitResult;
            if (target instanceof BlockHitResult) {
               BlockHitResult hit = (BlockHitResult)target;
               if (target.getType() == Type.BLOCK) {
                  BlockPos hitPos = hit.getBlockPos();
                  BlockPos machinePos = null;

                  for(BlockPos candidate : neighbours(client.level, hitPos)) {
                     boolean isFuzhou = client.level.getBlockEntity(candidate) instanceof FuzhouMachineBlockEntity;
                     boolean isXiamen = client.level.getBlockState(candidate).getBlock() instanceof XiamenTicketMachineBlock;
                     if (isFuzhou || isXiamen) {
                        machinePos = candidate;
                        break;
                     }
                  }

                  if (machinePos == null) {
                     return false;
                  }

                  FriendlyByteBuf buf = Net.buf();
                  buf.writeBlockPos(machinePos);
                  Net.sendToServer(CHANNEL_COPY, buf);
                  return true;
               }
            }

            return false;
         }
      } else {
         return false;
      }
   }
}
