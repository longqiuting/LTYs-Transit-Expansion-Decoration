package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import mtr.data.Platform;
import mtr.data.RailwayData;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PslNet {
   public static final ResourceLocation CHANNEL_OPEN = new ResourceLocation("mtrlte", "psl_open");
   public static final ResourceLocation CHANNEL_ACTION = new ResourceLocation("mtrlte", "psl_action");
   public static final ResourceLocation CHANNEL_SET_PLATFORM = new ResourceLocation("mtrlte", "psl_set_platform");
   public static final ResourceLocation CHANNEL_DOORS = new ResourceLocation("mtrlte", "psl_doors");
   public static final int ACTION_TOGGLE_ISOLATE = 0;
   public static final int ACTION_OPEN = 1;
   public static final int ACTION_CLOSE = 2;
   private static boolean registered;

   private PslNet() {
   }

   public static void register() {
      if (!registered) {
         registered = true;

         try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_ACTION, (server, player, handler, buf, responseSender) -> {
               BlockPos pos = buf.readBlockPos();
               int action = buf.readVarInt();
               server.execute(() -> apply(player, pos, action));
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] psl action channel unavailable", var2);
         }

         try {
            ServerPlayNetworking.registerGlobalReceiver(CHANNEL_SET_PLATFORM, (server, player, handler, buf, responseSender) -> {
               BlockPos pos = buf.readBlockPos();
               long platformId = buf.readLong();
               server.execute(() -> {
                  BlockEntity patt0$temp = player.getLevel().getBlockEntity(pos);
                  if (patt0$temp instanceof PslBlockEntity) {
                     PslBlockEntity psl = (PslBlockEntity)patt0$temp;
                     psl.setPlatformId(platformId);
                     player.displayClientMessage(new TranslatableComponent("message.mtrlte.psl.platform_set"), true);
                  }

               });
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] psl platform channel unavailable", var1);
         }

      }
   }

   public static void open(ServerPlayer player, BlockPos pos) {
      try {
         BlockEntity entity = player.getLevel().getBlockEntity(pos);
         if (!(entity instanceof PslBlockEntity)) {
            return;
         }

         PslBlockEntity psl = (PslBlockEntity)entity;
         FriendlyByteBuf buf = PacketByteBufs.create();
         buf.writeBlockPos(pos);
         buf.writeBoolean(psl.isolated());
         buf.writeLong(psl.platformId());
         buf.writeBoolean(psl.desiredOpen());
         List<Platform> platforms = new ArrayList();

         try {
            RailwayData data = RailwayData.getInstance(player.getLevel());
            if (data != null) {
               for(Platform p0 : data.platforms) {
                  if (p0.getMidPos().closerThan(pos, 64.0D)) {
                     platforms.add(p0);
                  }
               }
            }
         } catch (Throwable var9) {
         }

         platforms.sort(Comparator.comparing((p) -> p.name == null ? "" : p.name));
         buf.writeVarInt(platforms.size());

         for(Platform platform : platforms) {
            buf.writeLong(platform.id);
            buf.writeUtf(platform.name == null ? "" : platform.name, 96);
         }

         ServerPlayNetworking.send(player, CHANNEL_OPEN, buf);
      } catch (Throwable var10) {
         LteLog.LOGGER.warn("[lte] psl panel could not open at {}", pos, var10);
      }

   }

   public static void sendDoors(ServerLevel world, List<BlockPos> doors, Boolean open) {
      if (!doors.isEmpty()) {
         FriendlyByteBuf buf = PacketByteBufs.create();
         if (open == null) {
            buf.writeVarInt(0);
         } else {
            buf.writeVarInt(doors.size());

            for(BlockPos pos : doors) {
               buf.writeBlockPos(pos);
               buf.writeBoolean(open);
            }
         }

         for(ServerPlayer player : world.players()) {
            if (player.getLevel() == world) {
               ServerPlayNetworking.send(player, CHANNEL_DOORS, buf);
            }
         }

      }
   }

   private static void mirror(ServerPlayer player, BlockPos pos, PslBlockEntity psl) {
      for(BlockPos peer : PslRegistry.peers(player.getLevel(), psl.platformId(), pos)) {
         BlockEntity var6 = player.getLevel().getBlockEntity(peer);
         if (var6 instanceof PslBlockEntity) {
            PslBlockEntity other = (PslBlockEntity)var6;
            other.setIsolate(psl.isolated());
            other.setDesiredOpen(psl.desiredOpen());
         }
      }

   }

   private static void apply(ServerPlayer player, BlockPos pos, int action) {
      BlockEntity entity = player.getLevel().getBlockEntity(pos);
      if (entity instanceof PslBlockEntity) {
         PslBlockEntity psl = (PslBlockEntity)entity;
         switch(action) {
         case 0:
            boolean isolated = !psl.isolated();
            psl.setIsolate(isolated);
            if (isolated) {
               PslDoors.applyIsolation(player.getLevel(), psl.platformId(), psl.desiredOpen(), true);
            } else {
               PslDoors.clearIsolation(player.getLevel(), psl.platformId());
            }

            mirror(player, pos, psl);
            player.displayClientMessage(new TranslatableComponent(psl.isolated() ? "message.mtrlte.psl.isolated" : "message.mtrlte.psl.reset"), true);
            break;
         case 1:
            if (psl.isolated()) {
               psl.setDesiredOpen(true);
               PslDoors.applyIsolation(player.getLevel(), psl.platformId(), true, true);
               mirror(player, pos, psl);
            }
            break;
         case 2:
            if (psl.isolated()) {
               psl.setDesiredOpen(false);
               PslDoors.applyIsolation(player.getLevel(), psl.platformId(), false, true);
               mirror(player, pos, psl);
            }
         }

      }
   }
}
