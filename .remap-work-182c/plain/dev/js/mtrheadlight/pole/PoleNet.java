package dev.js.mtrheadlight.pole;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PoleNet {
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "pole_color");
   public static final byte KIND_OPEN = 0;
   public static final byte KIND_SET = 1;
   public static final byte KIND_RESET = 2;
   public static final byte KIND_SYNC = 3;
   public static final byte KIND_COPY = 4;
   private static final int MAX_DISTANCE = 64;
   private static boolean registered;

   private PoleNet() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            ServerPlayNetworking.registerGlobalReceiver(ID, (server, player, handler, buf, sender) -> {
               byte kind;
               BlockPos pos;
               int rgb;
               try {
                  kind = buf.readByte();
                  pos = buf.readBlockPos();
                  rgb = kind == 1 ? buf.readInt() : 0;
               } catch (Throwable var9) {
                  return;
               }

               server.execute(() -> {
                  if (kind == 1) {
                     applySet(player, pos, rgb);
                  } else if (kind == 2) {
                     applyReset(player, pos);
                  } else if (kind == 4) {
                     applyCopy(player, pos);
                  }

               });
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] pole colour channel unavailable", var1);
         }

      }
   }

   public static void sendOpen(ServerPlayer player, BlockPos pos, AmtrPoleBottomBlockEntity pole) {
      if (player != null && pos != null && pole != null && ServerPlayNetworking.canSend(player, ID)) {
         FriendlyByteBuf buf = PacketByteBufs.create();
         buf.writeByte(0);
         buf.writeBlockPos(pos);
         buf.writeInt(pole.isCustomMode() ? 1 : 0);
         buf.writeInt(pole.effectiveColor());
         ServerPlayNetworking.send(player, ID, buf);
      }
   }

   public static void sendSync(Level world, BlockPos pos, int mode, int rgb) {
      if (world instanceof ServerLevel) {
         ServerLevel serverWorld = (ServerLevel)world;
         if (pos != null) {
            for(ServerPlayer player : PlayerLookup.tracking(serverWorld, pos)) {
               if (ServerPlayNetworking.canSend(player, ID)) {
                  ServerPlayNetworking.send(player, ID, syncPacket(pos, mode, rgb));
               }
            }

            return;
         }
      }

   }

   public static FriendlyByteBuf syncPacket(BlockPos pos, int mode, int rgb) {
      FriendlyByteBuf buf = PacketByteBufs.create();
      buf.writeByte(3);
      buf.writeBlockPos(pos);
      buf.writeInt(mode);
      buf.writeInt(rgb & 16777215);
      return buf;
   }

   public static FriendlyByteBuf setPacket(BlockPos pos, int rgb) {
      FriendlyByteBuf buf = PacketByteBufs.create();
      buf.writeByte(1);
      buf.writeBlockPos(pos);
      buf.writeInt(rgb & 16777215);
      return buf;
   }

   public static FriendlyByteBuf resetPacket(BlockPos pos) {
      FriendlyByteBuf buf = PacketByteBufs.create();
      buf.writeByte(2);
      buf.writeBlockPos(pos);
      return buf;
   }

   public static FriendlyByteBuf copyPacket(BlockPos pos) {
      FriendlyByteBuf buf = PacketByteBufs.create();
      buf.writeByte(4);
      buf.writeBlockPos(pos);
      return buf;
   }

   private static void applySet(ServerPlayer player, BlockPos pos, int rgb) {
      AmtrPoleBottomBlockEntity pole = resolve(player, pos);
      if (pole != null) {
         pole.setCustomColor(rgb & 16777215);
         LteLog.LOGGER.debug("[lte] pole at {} coloured #{}", pos, String.format("%06X", rgb & 16777215));
      }
   }

   private static void applyReset(ServerPlayer player, BlockPos pos) {
      AmtrPoleBottomBlockEntity pole = resolve(player, pos);
      if (pole != null) {
         pole.resetToStationColor();
      }
   }

   private static void applyCopy(ServerPlayer player, BlockPos pos) {
      AmtrPoleBottomBlockEntity pole = resolve(player, pos);
      if (pole != null) {
         ItemStack held = player.getMainHandItem();
         if (held.getItem() instanceof AmtrPoleBottomItem) {
            PoleItemData.write(held, pole.isCustomMode(), pole.customColor());
            player.containerMenu.broadcastChanges();
            player.inventoryMenu.broadcastChanges();
            player.displayClientMessage(new TranslatableComponent("message.mtrlte.amtr_pole.copied", new Object[]{pole.isCustomMode() ? "#" + String.format("%06X", pole.customColor()) : (new TranslatableComponent("message.mtrlte.amtr_pole.auto")).getString()}), true);
            LteLog.LOGGER.debug("[lte] pole at {} copied to {}'s hand", pos, player.getName().getString());
         }
      }
   }

   private static AmtrPoleBottomBlockEntity resolve(ServerPlayer player, BlockPos pos) {
      if (player != null && pos != null) {
         Level world = player.getLevel();
         if (world != null && world.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) {
            if (player.blockPosition().distSqr(pos) > 4096.0D) {
               return null;
            } else if (!(world.getBlockState(pos).getBlock() instanceof AmtrPoleBottomBlock)) {
               return null;
            } else {
               BlockEntity var4 = world.getBlockEntity(pos);
               AmtrPoleBottomBlockEntity var10000;
               if (var4 instanceof AmtrPoleBottomBlockEntity) {
                  AmtrPoleBottomBlockEntity pole = (AmtrPoleBottomBlockEntity)var4;
                  var10000 = pole;
               } else {
                  var10000 = null;
               }

               return var10000;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }
}
