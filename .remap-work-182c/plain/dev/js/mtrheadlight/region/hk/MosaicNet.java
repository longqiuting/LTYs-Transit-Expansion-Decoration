package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class MosaicNet {
   public static final ResourceLocation CHANNEL_OPEN = new ResourceLocation("mtrlte", "mosaic_open");
   public static final ResourceLocation CHANNEL_SAVE = new ResourceLocation("mtrlte", "mosaic_save");
   public static final ResourceLocation CHANNEL_COPY_ITEM = new ResourceLocation("mtrlte", "mosaic_copy_item");
   private static boolean registered;

   private MosaicNet() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_SAVE, (server, player, handler, buf, responseSender) -> {
               BlockPos pos = buf.readBlockPos();
               int count = Math.min(buf.readVarInt(), 384);
               int[] indices = new int[count];
               int[] rgb = new int[count];

               for(int i = 0; i < count; ++i) {
                  indices[i] = buf.readVarInt();
                  rgb[i] = buf.readInt();
               }

               server.execute(() -> {
                  BlockEntity entity = player.getLevel().getBlockEntity(pos);
                  if (entity instanceof MosaicTileBlockEntity) {
                     MosaicTileBlockEntity mosaic = (MosaicTileBlockEntity)entity;
                     mosaic.apply(indices, rgb);
                  }

               });
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] mosaic channel unavailable", var2);
         }

         try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_COPY_ITEM, (server, player, handler, buf, responseSender) -> {
               BlockPos pos = buf.readBlockPos();
               server.execute(() -> {
                  BlockEntity patt0$temp = player.getLevel().getBlockEntity(pos);
                  if (patt0$temp instanceof MosaicTileBlockEntity) {
                     MosaicTileBlockEntity mosaic;
                     label24: {
                        mosaic = (MosaicTileBlockEntity)patt0$temp;
                        stack = player.getMainHandItem();
                        Item patt1$temp = stack.getItem();
                        if (patt1$temp instanceof BlockItem) {
                           BlockItem item = (BlockItem)patt1$temp;
                           if (item.getBlock() == HkMosaicTiles.block()) {
                              break label24;
                           }
                        }

                        stack = new ItemStack(HkMosaicTiles.block());
                        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                     }

                     int[] data = new int[384];

                     for(int i = 0; i < data.length; ++i) {
                        data[i] = mosaic.colorOf(i);
                     }

                     stack.getOrCreateTag().putIntArray("MosaicColors", data);
                     player.displayClientMessage(new TranslatableComponent("message.mtrlte.mosaic.copied"), true);
                  }
               });
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] mosaic channel unavailable", var1);
         }

      }
   }

   public static void open(ServerPlayer player, BlockPos pos) {
      try {
         BlockEntity entity = player.getLevel().getBlockEntity(pos);
         if (!(entity instanceof MosaicTileBlockEntity)) {
            return;
         }

         MosaicTileBlockEntity mosaic = (MosaicTileBlockEntity)entity;
         FriendlyByteBuf buf = PacketByteBufs.create();
         buf.writeBlockPos(pos);

         for(int i = 0; i < 384; ++i) {
            buf.writeInt(mosaic.colorOf(i));
         }

         ServerPlayNetworking.send(player, CHANNEL_OPEN, buf);
      } catch (Throwable var6) {
         LteLog.LOGGER.warn("[lte] mosaic panel could not open at {}", pos, var6);
      }

   }
}
