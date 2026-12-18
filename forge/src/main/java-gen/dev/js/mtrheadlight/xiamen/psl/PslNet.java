package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import mtr.data.Platform;
import mtr.data.RailwayData;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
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
            Net.registerServer(CHANNEL_ACTION, (server, player, buf) -> {
               BlockPos pos = buf.readBlockPos();
               int action = buf.readVarInt();
               server.execute(() -> apply(player, pos, action));
            });
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] psl action channel unavailable", var2);
         }

         try {
            Net.registerServer(CHANNEL_SET_PLATFORM, (server, player, buf) -> {
               BlockPos pos = buf.readBlockPos();
               long platformId = buf.readLong();
               server.execute(() -> {
                  BlockEntity patt0$temp = player.level().getBlockEntity(pos);
                  if (patt0$temp instanceof PslBlockEntity) {
                     PslBlockEntity psl = (PslBlockEntity)patt0$temp;
                     psl.setPlatformId(platformId);
                     player.displayClientMessage(Component.translatable("message.mtrlte.psl.platform_set"), true);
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
         BlockEntity entity = player.level().getBlockEntity(pos);
         if (!(entity instanceof PslBlockEntity)) {
            return;
         }

         PslBlockEntity psl = (PslBlockEntity)entity;
         FriendlyByteBuf buf = Net.buf();
         buf.writeBlockPos(pos);
         buf.writeBoolean(psl.isolated());
         buf.writeLong(psl.platformId());
         buf.writeBoolean(psl.desiredOpen());
         List<Platform> platforms = new ArrayList();

         try {
            RailwayData data = RailwayData.getInstance(player.level());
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

         Net.send(player, CHANNEL_OPEN, buf);
      } catch (Throwable var10) {
         LteLog.LOGGER.warn("[lte] psl panel could not open at {}", pos, var10);
      }

   }

   public static void sendDoors(ServerLevel world, List<BlockPos> doors, Boolean open) {
      if (!doors.isEmpty()) {
         FriendlyByteBuf buf = Net.buf();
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
            if (player.level() == world) {
               Net.send(player, CHANNEL_DOORS, buf);
            }
         }

      }
   }

   private static void mirror(ServerPlayer player, BlockPos pos, PslBlockEntity psl) {
      for(BlockPos peer : PslRegistry.peers(player.level(), psl.platformId(), pos)) {
         BlockEntity var6 = player.level().getBlockEntity(peer);
         if (var6 instanceof PslBlockEntity) {
            PslBlockEntity other = (PslBlockEntity)var6;
            other.setIsolate(psl.isolated());
            other.setDesiredOpen(psl.desiredOpen());
         }
      }

   }

   private static void apply(ServerPlayer player, BlockPos pos, int action) {
      MinecraftServer server = player.getServer();
      if (server != null && !DashboardRules.canPsl(server, player)) {
         player.displayClientMessage(Component.translatable("message.mtrlte.psl.denied"), false);
      } else {
         BlockEntity entity = player.level().getBlockEntity(pos);
         if (entity instanceof PslBlockEntity) {
            PslBlockEntity psl = (PslBlockEntity)entity;
            switch(action) {
            case 0:
               boolean isolated = !psl.isolated();
               psl.setIsolate(isolated);
               if (isolated) {
                  PslDoors.applyIsolation(player.level(), psl.platformId(), psl.desiredOpen(), true);
               } else {
                  PslDoors.clearIsolation(player.level(), psl.platformId());
               }

               mirror(player, pos, psl);
               player.displayClientMessage(Component.translatable(psl.isolated() ? "message.mtrlte.psl.isolated" : "message.mtrlte.psl.reset"), true);
               break;
            case 1:
               if (psl.isolated()) {
                  psl.setDesiredOpen(true);
                  PslDoors.applyIsolation(player.level(), psl.platformId(), true, true);
                  mirror(player, pos, psl);
               }
               break;
            case 2:
               if (psl.isolated()) {
                  psl.setDesiredOpen(false);
                  PslDoors.applyIsolation(player.level(), psl.platformId(), false, true);
                  mirror(player, pos, psl);
               }
            }

         }
      }
   }
}
