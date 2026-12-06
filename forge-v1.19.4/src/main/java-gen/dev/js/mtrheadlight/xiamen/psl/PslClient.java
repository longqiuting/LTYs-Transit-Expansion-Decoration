package dev.js.mtrheadlight.xiamen.psl;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Ticks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

/**
 * PSL 的客户端专用代码（面板包 + 门覆写包 + 每 10 tick 的第三方门状态补推）。
 *
 * <p>单独成类的原因：{@link PslObjects} 在<b>服务端入口</b>里被
 * {@code Lted1194} 的 {@code PslObjects::register} 方法引用 —— Forge 的
 * {@code RuntimeDistCleaner} 在加载 {@code PslObjects} 时会校验它的全部方法，
 * 方法体里只要出现 {@code ClientLevel} 的局部变量/字段访问，专用服务端就直接抛
 * {@code Attempted to load class net/minecraft/client/multiplayer/ClientLevel for
 * invalid dist DEDICATED_SERVER}（1.20.1 树实测）。搬到这里以后，服务端永远不会加载本类。
 */
public final class PslClient {
   private static boolean clientRegistered;
   private static int clientReapply;

   private PslClient() {
   }

   public static void registerClient() {
      try {
         Ticks.client((client) -> {
            if (client.level != null && ++clientReapply % 10 == 0) {
               PslDoorOverride.entries(client.level).forEach((key, open) -> {
                  BlockPos pos = BlockPos.of(key);
                  PslAdapters.apply(client.level, pos, open);
                  PslAdapters.applyMetropolis(client.level, pos, open);
               });
            }
         });
      } catch (Throwable var3) {
         LteLog.LOGGER.warn("[lte] psl client reapply unavailable", var3);
      }

      try {
         Net.registerClient(PslNet.CHANNEL_DOORS, (client, buf) -> {
            int count = buf.readVarInt();
            List<BlockPos> positions = new ArrayList();
            List<Boolean> states = new ArrayList();

            for(int i = 0; i < count; ++i) {
               positions.add(buf.readBlockPos());
               states.add(buf.readBoolean());
            }

            client.execute(() -> {
               ClientLevel world = Minecraft.getInstance().level;
               if (world != null) {
                  PslDoorOverride.clearOverrides(world);

                  for(int i = 0; i < positions.size(); ++i) {
                     PslDoorOverride.put(world, (BlockPos)positions.get(i), states.get(i));
                     PslAdapters.apply(world, (BlockPos)positions.get(i), states.get(i));
                  }

               }
            });
         });
      } catch (Throwable var2) {
         LteLog.LOGGER.warn("[lte] psl door override channel unavailable", var2);
      }

      if (!clientRegistered) {
         clientRegistered = true;

         try {
            Net.registerClient(PslNet.CHANNEL_OPEN, (client, buf) -> {
               BlockPos pos = buf.readBlockPos();
               boolean isolated = buf.readBoolean();
               long platformId = buf.readLong();
               boolean desiredOpen = buf.readBoolean();
               int count = buf.readVarInt();
               long[] ids = new long[count];
               String[] names = new String[count];

               for(int i = 0; i < count; ++i) {
                  ids[i] = buf.readLong();
                  names[i] = buf.readUtf(96);
               }

               client.execute(() -> Minecraft.getInstance().setScreen(new PslScreen(pos, isolated, platformId, desiredOpen, ids, names)));
            });
         } catch (Throwable var1) {
            LteLog.LOGGER.warn("[lte] psl panel unavailable on the client", var1);
         }

      }
   }
}
