package dev.js.mtrheadlight.region.hk;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public final class MosaicClipboard {
   public static final String TAG_ITEM_COLORS = "MosaicColors";
   private static int[] block = null;
   private static int[] face = null;

   private MosaicClipboard() {
   }

   public static int[] blockData() {
      return block;
   }

   public static int[] faceData() {
      return face;
   }

   public static void setFace(int[] data) {
      face = data == null ? null : (int[])data.clone();
   }

   public static void setBlock(int[] data) {
      block = data == null ? null : (int[])data.clone();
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
                  BlockEntity data = client.level.getBlockEntity(hit.getBlockPos());
                  if (!(data instanceof MosaicTileBlockEntity)) {
                     return false;
                  }

                  MosaicTileBlockEntity mosaic = (MosaicTileBlockEntity)data;
                  int[] var6 = new int[384];

                  for(int buf = 0; buf < var6.length; ++buf) {
                     var6[buf] = mosaic.colorOf(buf);
                  }

                  setBlock(var6);
                  FriendlyByteBuf buf = PacketByteBufs.create();
                  buf.writeBlockPos(hit.getBlockPos());
                  ClientPlayNetworking.send(MosaicNet.CHANNEL_COPY_ITEM, buf);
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
