package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.LteLog;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Renderers;
import dev.js.mtrheadlight.forge.platform.Resources;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public final class RopeFenceClient {
   private static final ResourceLocation RELOAD_ID = new ResourceLocation("mtrlte", "rope_icons");

   private RopeFenceClient() {
   }

   public static void register() {
      try {
         Renderers.ber(RopeFenceBlocks.entityType(), RopeFenceRenderer::new);
         LteLog.LOGGER.info("[lte] rope fence renderer registered: {}", RopeFenceRenderer.class.getSimpleName());
      } catch (Throwable var4) {
         LteLog.LOGGER.error("[lte] could not register the rope fence renderer", var4);
      }

      try {
         Net.registerClient(RopeFenceNet.ID, (client, buf) -> {
            byte kind;
            RopeConfig cfg;
            try {
               kind = buf.readByte();
               cfg = RopeConfig.readBuf(buf);
            } catch (Throwable var7) {
               return;
            }

            client.execute(() -> {
               if (kind == 0) {
                  RopeConfigClient.set(cfg);
                  client.setScreen(new RopeFenceConfigScreen(cfg));
               } else if (kind == 1) {
                  RopeConfigClient.set(cfg);
               }

            });
         });
      } catch (Throwable var3) {
         LteLog.LOGGER.warn("[lte] rope fence config channel (client side) unavailable", var3);
      }

      try {
         Resources.registerClient(new RopeFenceClient.IconsListener());
      } catch (Throwable var2) {
         LteLog.LOGGER.warn("[lte] rope icons: reload listener unavailable", var2);
      }

      try {
         Net.onDisconnect(() -> RopeConfigClient.clear());
      } catch (Throwable var1) {
      }

   }

   private static final class IconsListener implements Resources.ReloadListener {
      public ResourceLocation getFabricId() {
         return RopeFenceClient.RELOAD_ID;
      }

      public CompletableFuture<Void> load(ResourceManager manager, ProfilerFiller profiler, Executor executor) {
         return CompletableFuture.completedFuture((Void)null);
      }

      public CompletableFuture<Void> apply(Void data, ResourceManager manager, ProfilerFiller profiler, Executor executor) {
         try {
            RopeIconCache.clear();
         } catch (Throwable var6) {
            LteLog.LOGGER.warn("[lte] rope icons: could not clear the cache", var6);
         }

         return CompletableFuture.completedFuture((Void)null);
      }
   }
}
