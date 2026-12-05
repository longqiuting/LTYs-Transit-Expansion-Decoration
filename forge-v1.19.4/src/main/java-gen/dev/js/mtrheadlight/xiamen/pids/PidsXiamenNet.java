package dev.js.mtrheadlight.xiamen.pids;

import dev.js.mtrheadlight.LteLog;
import mtr.block.IBlock;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PidsXiamenNet {
   public static final ResourceLocation ID = new ResourceLocation("mtrlte", "pids_xiamen");
   private static final byte KIND_OPEN = 0;
   private static final byte KIND_AD = 1;
   private static final byte KIND_CATEGORIES = 2;
   /** 包 3：这块屏单独挑一张广告（pos + string）。 */
   private static final byte KIND_AD_IMAGE = 3;
   /** 单张广告 id 的字符上限（和 PidsXiamenBlockEntity#setAdImage 的截断一致）。 */
   private static final int MAX_AD_IMAGE = 256;
   private static boolean registeredServer;

   private PidsXiamenNet() {
   }

   public static void registerServer() {
      if (!registeredServer) {
         registeredServer = true;

         try {
            Net.registerServer(ID, (server, player, buf) -> {
               try {
                  byte kind = buf.readByte();
                  if (kind != 1 && kind != 2 && kind != 3) {
                     return;
                  }

                  BlockPos pos = buf.readBlockPos();
                  if (kind == 3) {
                     String image = buf.readUtf(MAX_AD_IMAGE);
                     // 网络线程读包、主线程写方块实体。
                     server.execute(() -> applyAdImage(player, pos, image));
                     return;
                  }

                  if (kind == 1) {
                     int index = buf.readVarInt();
                     server.execute(() -> applyAdIndex(player, pos, index));
                     return;
                  }

                  int count = buf.readVarInt();
                  long[] ids = new long[Math.max(0, Math.min(count, 256))];

                  for(int i = 0; i < ids.length; ++i) {
                     ids[i] = buf.readLong();
                  }

                  server.execute(() -> applyCategories(player, pos, ids));
               } catch (Throwable var10) {
                  LteLog.LOGGER.warn("[lte] xiamen pids: bad config packet", var10);
               }

            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not register the server receiver", var1);
         }

      }
   }

   private static void applyAdIndex(ServerPlayer player, BlockPos pos, int index) {
      PidsXiamenBlockEntity pids = reachable(player, pos);
      if (pids != null) {
         try {
            pids.setAdvertisementIndex(index);
            pids.syncData();
         } catch (Throwable var5) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not apply the advertisement index", var5);
         }

      }
   }

   private static void applyCategories(ServerPlayer player, BlockPos pos, long[] ids) {
      PidsXiamenBlockEntity pids = reachable(player, pos);
      if (pids != null) {
         try {
            pids.setAdCategories(ids);
            pids.syncData();
         } catch (Throwable var5) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not apply the advertisement categories", var5);
         }

      }
   }

   /**
    * 写「这块屏单独挑的那一张广告」并同步（空串 = 取消单张，回到按分类播）。
    *
    * <p>权限 / 距离 / 坐标校验全在 {@link #reachable} 里，和 {@link #applyCategories} 同一条路；
    * 写进方块实体时两个字段互斥，{@link PidsXiamenBlockEntity#setAdImage(String)} 会顺手清掉分类。
    */
   private static void applyAdImage(ServerPlayer player, BlockPos pos, String image) {
      PidsXiamenBlockEntity pids = reachable(player, pos);
      if (pids != null) {
         try {
            pids.setAdImage(image);
            pids.syncData();
         } catch (Throwable var5) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not apply the advertisement image", var5);
         }

      }
   }

   private static PidsXiamenBlockEntity reachable(ServerPlayer player, BlockPos pos) {
      try {
         if (player != null && !player.isRemoved()) {
            Level world = player.getLevel();
            if (world == null) {
               return null;
            } else {
               BlockPos dataPos = PidsXiamenBlock.dataPos(world, pos);
               BlockEntity var5 = world.getBlockEntity(dataPos);
               if (var5 instanceof PidsXiamenBlockEntity) {
                  PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)var5;
                  return player.blockPosition().distSqr(dataPos) > 64.0D ? null : pids;
               } else {
                  return null;
               }
            }
         } else {
            return null;
         }
      } catch (Throwable var6) {
         return null;
      }
   }

   public static void openScreen(ServerPlayer player, Level world, BlockPos pos) {
      if (player != null && world != null) {
         try {
            BlockPos partnerPos = partner(world, pos);

            for(BlockPos each : new BlockPos[]{pos, partnerPos}) {
               if (each != null) {
                  BlockEntity var9 = world.getBlockEntity(each);
                  if (var9 instanceof PidsXiamenBlockEntity) {
                     PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)var9;
                     pids.syncData();
                  }
               }
            }

            BlockPos dataPos = PidsXiamenBlock.dataPos(world, pos);
            send(player, dataPos, partnerPos == null ? dataPos : partnerPos);
         } catch (Throwable var10) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not open the config screen", var10);
         }

      }
   }

   public static void openScreenAt(ServerPlayer player, Level world, BlockPos dataPos, BlockPos partnerPos) {
      if (player != null && world != null && dataPos != null) {
         try {
            for(BlockPos each : new BlockPos[]{dataPos, partnerPos}) {
               if (each != null) {
                  BlockEntity var9 = world.getBlockEntity(each);
                  if (var9 instanceof PidsXiamenBlockEntity) {
                     PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)var9;
                     pids.syncData();
                  }
               }
            }

            send(player, dataPos, partnerPos == null ? dataPos : partnerPos);
         } catch (Throwable var10) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not open the config screen", var10);
         }

      }
   }

   private static void send(ServerPlayer player, BlockPos dataPos, BlockPos partnerPos) {
      if (Net.canSend(player, ID)) {
         FriendlyByteBuf buf = Net.buf();
         buf.writeByte(0);
         buf.writeBlockPos(dataPos);
         buf.writeBlockPos(partnerPos == null ? dataPos : partnerPos);
         Net.send(player, ID, buf);
      }
   }

   private static BlockPos partner(Level world, BlockPos pos) {
      Direction facing = (Direction)IBlock.getStatePropertySafe(world, pos, HorizontalDirectionalBlock.FACING);
      if (facing == null) {
         return pos;
      } else {
         BlockPos other = pos.relative(facing);
         return world.getBlockState(other).getBlock() instanceof PidsXiamenBlock ? other : pos;
      }
   }

   static PidsXiamenNet.OpenPacket readOpen(FriendlyByteBuf buf) {
      return new PidsXiamenNet.OpenPacket(buf.readBlockPos(), buf.readBlockPos());
   }

   public static FriendlyByteBuf ad(BlockPos pos, int index) {
      FriendlyByteBuf buf = Net.buf();
      buf.writeByte(1);
      buf.writeBlockPos(pos);
      buf.writeVarInt(Math.max(0, index));
      return buf;
   }

   public static FriendlyByteBuf categories(BlockPos pos, long[] ids) {
      FriendlyByteBuf buf = Net.buf();
      buf.writeByte(2);
      buf.writeBlockPos(pos);
      int count = ids == null ? 0 : ids.length;
      buf.writeVarInt(count);

      for(int i = 0; i < count; ++i) {
         buf.writeLong(ids[i]);
      }

      return buf;
   }

   static byte readKind(FriendlyByteBuf buf) {
      return buf.readByte();
   }

   /** 客户端 → 服务端：这块屏单独挑哪一张广告（空串 = 取消单张，回到按分类）。 */
   public static FriendlyByteBuf adImage(BlockPos pos, String image) {
      FriendlyByteBuf buf = Net.buf();
      buf.writeByte(3);
      buf.writeBlockPos(pos);
      String value = image == null ? "" : image;
      buf.writeUtf(value.length() > MAX_AD_IMAGE ? value.substring(0, MAX_AD_IMAGE) : value);
      return buf;
   }

   /**
    * 客户端：把「单张广告」发给服务端（服务端写完会 setChanged + syncData）。
    *
    * <p>和 PidsXiamenAdsScreen 发分类是同一套：先判通道能不能发，发不出去就只留在
    * 客户端那份方块实体里（单人世界里服务端和客户端本来就是同一个 JVM）。
    */
   public static void sendAdImage(BlockPos pos, String image) {
      try {
         if (Net.canSend(ID)) {
            Net.sendToServer(ID, adImage(pos, image));
         }
      } catch (Throwable var3) {
         LteLog.LOGGER.warn("[lte] xiamen pids: could not send the advertisement image", var3);
      }
   }

   static boolean isOpen(byte kind) {
      return kind == 0;
   }

   static record OpenPacket(BlockPos dataPos, BlockPos partnerPos) {
   }
}
