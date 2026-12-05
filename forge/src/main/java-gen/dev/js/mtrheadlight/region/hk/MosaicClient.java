package dev.js.mtrheadlight.region.hk;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.js.mtrheadlight.forge.platform.Colors;

public final class MosaicClient {
   private static boolean initialised;

   private MosaicClient() {
   }

   /**
    * 颜色变了之后，把这块瓷砖所在的区块段排进重建队列。
    *
    * <p>tint 是<b>烘进区块网格</b>的：BE 数据包到客户端只走 BlockEntity#load，原版不会因此重建网格；
    * 服务端 updateListeners 发下来的方块更新，客户端发现 state 是同一个实例，直接 early-return，
    * 也不重建。于是新颜色要等到隔壁方块变化、整段被顺带重烘才「突然出现」。
    *
    * <p>{@code setSectionDirtyWithNeighbors} 是无条件重建（不像 setBlocksDirty 会比较 old/new），
    * 参数是<b>区块坐标</b>，所以这里右移 4 位。
    */
   public static void scheduleRerender(BlockPos pos) {
      Minecraft client = Minecraft.getInstance();
      if (client == null || client.level == null || pos == null) {
         return;
      }

      try {
         client.level.setSectionDirtyWithNeighbors(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
      } catch (Throwable var2) {
         LteLog.LOGGER.debug("[lte] mosaic: could not schedule a re-render", var2);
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
            }, HkMosaicTiles.block());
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
