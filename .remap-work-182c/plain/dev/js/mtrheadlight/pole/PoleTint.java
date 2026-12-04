package dev.js.mtrheadlight.pole;

import dev.js.mtrheadlight.LteLog;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public final class PoleTint {
   private static final Map<String, Integer> CLIENT_COLORS = new ConcurrentHashMap();
   private static final int CLIENT_CACHE_LIMIT = 4096;

   private PoleTint() {
   }

   public static void register() {
      try {
         AmtrPoleBottomBlock block = PoleBlocks.bottom();
         if (block == null) {
            return;
         }

         ColorProviderRegistry.BLOCK.register((BlockColor)(state, world, pos, tintIndex) -> {
            if (tintIndex == 0 && world instanceof Level) {
               Level level = (Level)world;
               if (pos != null) {
                  int rgb = colorAt(level, pos);
                  return -16777216 | rgb;
               }
            }

            return -1;
         }, new Block[]{block});
         LteLog.LOGGER.info("[lte] pole tint provider registered");
      } catch (Throwable var1) {
         LteLog.LOGGER.warn("[lte] pole tint provider unavailable (the groove stays white)", var1);
      }

   }

   private static int colorAt(Level world, BlockPos pos) {
      try {
         int fromEntity = AmtrPoleBottomBlock.effectiveTint(world, pos) & 16777215;
         if (fromEntity != 16777215) {
            return fromEntity;
         } else {
            if (CLIENT_COLORS.size() > 4096) {
               CLIENT_COLORS.clear();
            }

            String key = String.valueOf(world.dimension().location()) + "#" + pos.asLong();
            int cached = CLIENT_COLORS.computeIfAbsent(key, (k) -> PoleColors.resolve(world, pos));
            return cached == 0 ? 16777215 : cached & 16777215;
         }
      } catch (Throwable var5) {
         return 16777215;
      }
   }
}
