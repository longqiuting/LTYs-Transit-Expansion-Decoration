package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.TranslatableComponent;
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
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_COPY, (server, player, handler, buf, responseSender) -> {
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

      for(BlockPos candidate : neighbours(player.getLevel(), pos)) {
         BlockEntity var6 = player.getLevel().getBlockEntity(candidate);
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
         config.putString("Text", machine.ledText());
         config.putBoolean("Scroll", machine.ledScroll());
         stack.getOrCreateTag().put("MachineConfig", config);
         player.displayClientMessage(new TranslatableComponent("message.mtrlte.mosaic.copied"), true);
      }
   }

   private static void copyXiamenMachine(ServerPlayer player, BlockPos pos) {
      for(BlockPos candidate : neighbours(player.getLevel(), pos)) {
         BlockState state = player.getLevel().getBlockState(candidate);
         Block stack = state.getBlock();
         if (stack instanceof XiamenTicketMachineBlock) {
            XiamenTicketMachineBlock block;
            label16: {
               block = (XiamenTicketMachineBlock)stack;
               stack = player.getMainHandItem();
               Item var8 = stack.getItem();
               if (var8 instanceof BlockItem) {
                  BlockItem item = (BlockItem)var8;
                  if (item.getBlock() == block) {
                     break label16;
                  }
               }

               stack = new ItemStack(block);
               player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }

            CompoundTag config = new CompoundTag();
            config.putInt("Mode", block.uiOf(state).ordinal());
            stack.getOrCreateTag().put("MachineConfig", config);
            player.displayClientMessage(new TranslatableComponent("message.mtrlte.mosaic.copied"), true);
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

                  FriendlyByteBuf buf = PacketByteBufs.create();
                  buf.writeBlockPos(machinePos);
                  ClientPlayNetworking.send(CHANNEL_COPY, buf);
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
