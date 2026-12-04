package dev.js.mtrheadlight.xiamen.pids;

import dev.js.mtrheadlight.LteLog;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public final class PidsCopy {
   public static final ResourceLocation CHANNEL_COPY = new ResourceLocation("mtrlte", "pids_copy");
   public static final String TAG_CATEGORIES = "PidsAdCategories";
   private static boolean registered;

   private PidsCopy() {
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
            LteLog.LOGGER.warn("[lte] pids copy channel unavailable", var1);
         }

      }
   }

   private static void copyToHeldItem(ServerPlayer player, BlockPos pos) {
      for(BlockPos candidate : candidates(player.getLevel(), pos)) {
         BlockEntity entity = player.getLevel().getBlockEntity(candidate);
         if (entity instanceof PidsXiamenBlockEntity) {
            PidsXiamenBlockEntity pids;
            ItemStack stack;
            label16: {
               pids = (PidsXiamenBlockEntity)entity;
               BlockState state = player.getLevel().getBlockState(candidate);
               stack = player.getMainHandItem();
               Item var9 = stack.getItem();
               if (var9 instanceof BlockItem) {
                  BlockItem item = (BlockItem)var9;
                  if (item.getBlock() == state.getBlock()) {
                     break label16;
                  }
               }

               stack = new ItemStack(state.getBlock());
               player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            }

            CompoundTag nbt = stack.getOrCreateTag();
            nbt.putLongArray("PidsAdCategories", pids.getAdCategories());
            player.displayClientMessage(new TranslatableComponent("message.mtrlte.pids.copied"), true);
            return;
         }
      }

   }

   private static List<BlockPos> candidates(BlockGetter world, BlockPos pos) {
      List<BlockPos> out = new ArrayList();
      out.add(pos);
      Block block = world.getBlockState(pos).getBlock();

      for(Direction direction : Direction.values()) {
         BlockPos next = pos.relative(direction);
         if (world.getBlockState(next).getBlock() == block) {
            out.add(next);
         }
      }

      return out;
   }

   public static void applyOnPlace(Level world, BlockPos pos, ItemStack stack) {
      CompoundTag nbt = stack.getTag();
      if (nbt != null && nbt.contains("PidsAdCategories")) {
         long[] ids = nbt.getLongArray("PidsAdCategories");

         for(BlockPos candidate : candidates(world, pos)) {
            BlockEntity t = world.getBlockEntity(candidate);
            if (t instanceof PidsXiamenBlockEntity) {
               PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)t;
               pids.setAdCategories(ids);

               try {
                  pids.syncData();
               } catch (Throwable var9) {
                  LteLog.LOGGER.debug("[lte] pids copy: could not sync", var9);
               }
            }
         }

      }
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
                  if (!(client.level.getBlockState(hit.getBlockPos()).getBlock() instanceof PidsXiamenBlock)) {
                     return false;
                  }

                  FriendlyByteBuf buf = PacketByteBufs.create();
                  buf.writeBlockPos(hit.getBlockPos());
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
