package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Colors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class MosaicClient {
   private static boolean initialised;

   private MosaicClient() {
   }

   public static void scheduleRerender(BlockPos pos) {
      Minecraft client = Minecraft.getInstance();
      if (client.level != null) {
         client.level.setSectionDirtyWithNeighbors(pos.getX(), pos.getY(), pos.getZ());
      }
   }

   public static void init() {
      if (!initialised) {
         initialised = true;

         try {
            Colors.block((BlockColor)(state, world, pos, tintIndex) -> {
               if (world != null && pos != null) {
                  BlockEntity patt0$temp = world.getBlockEntity(pos);
                  if (patt0$temp instanceof MosaicTileBlockEntity) {
                     MosaicTileBlockEntity mosaic = (MosaicTileBlockEntity)patt0$temp;
                     int rgb = mosaic.colorOf(tintIndex);
                     return rgb == 0 ? -1 : rgb;
                  } else {
                     return -1;
                  }
               } else {
                  return -1;
               }
            }, new Block[]{HkMosaicTiles.block()});
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] mosaic colour provider unavailable", var2);
         }

         try {
            Net.registerClient(MosaicNet.CHANNEL_OPEN, (client, buf) -> {
               BlockPos pos = buf.readBlockPos();
               int[] colors = new int[384];

               for(int i = 0; i < colors.length; ++i) {
                  colors[i] = buf.readInt();
               }

               client.execute(() -> Minecraft.getInstance().setScreen(new MosaicScreen(pos, colors)));
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] mosaic panel unavailable on the client", var1);
         }

      }
   }
}
