package dev.js.mtrheadlight.pole;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public final class PoleProbe {
   private static long lastLog;

   private PoleProbe() {
   }

   public static void register() {
      try {
         ClientTickEvents.END_CLIENT_TICK.register(PoleProbe::onTick);
         LteLog.LOGGER.info("[lte] pole probe armed (aim at a pole to dump a one-shot report)");
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] pole probe unavailable", var1);
      }

   }

   private static void onTick(Minecraft client) {
      if (client.level != null && client.player != null) {
         long now = System.currentTimeMillis();
         if (now - lastLog >= 2000L) {
            HitResult pos = client.hitResult;
            if (pos instanceof BlockHitResult) {
               BlockHitResult hit = (BlockHitResult)pos;
               if (hit.getType() == Type.BLOCK) {
                  BlockPos pos = hit.getBlockPos();
                  BlockState state = client.level.getBlockState(pos);
                  Block block = state.getBlock();
                  Block middle = PoleBlocks.middle();
                  if (block instanceof AmtrPoleBottomBlock || middle != null && block == middle) {
                     lastLog = now;
                     Object entity = client.level.getBlockEntity(pos);
                     int quads = -1;
                     boolean builtin = false;

                     try {
                        BakedModel model = client.getBlockRenderer().getBlockModel(state);
                        builtin = model.isCustomRenderer();
                        int total = 0;

                        for(Direction direction : Direction.values()) {
                           total += model.getQuads(state, direction, RandomSource.create(42L)).size();
                        }

                        total += model.getQuads(state, (Direction)null, RandomSource.create(42L)).size();
                        quads = total;
                     } catch (Throwable var17) {
                        LteLog.LOGGER.warn("[lte] pole probe: model lookup failed", var17);
                     }

                     LteLog.LOGGER.info("[lte] pole probe: pos={} state={} renderType={} block={} be={} builtin={} quads={}", new Object[]{pos, state, state.getRenderShape(), block, entity == null ? "none" : entity.getClass().getSimpleName(), builtin, quads});
                     return;
                  }

                  return;
               }
            }

         }
      }
   }
}
