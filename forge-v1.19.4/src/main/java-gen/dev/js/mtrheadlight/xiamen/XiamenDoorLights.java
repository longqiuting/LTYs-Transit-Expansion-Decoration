package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.decor.DecorConfig;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.world.level.block.Block;

public final class XiamenDoorLights {
   private XiamenDoorLights() {
   }

   public static String colorFor(Block block) {
      XiamenLine line = XiamenObjects.lineOf(block);

      try {
         DecorConfig cfg = DecorConfig.get();
         if (cfg == null) {
            return line.doorLight();
         } else {
            String byLine = lookup(cfg.doorLightByLine, line.number);
            if (byLine != null) {
               return DecorConfig.normalizeDoorLightColor(byLine);
            } else {
               String global = DecorConfig.normalizeDoorLightColor(cfg.doorLightColor);
               return !"orange".equals(global) ? global : line.doorLight();
            }
         }
      } catch (Throwable var5) {
         return line.doorLight();
      }
   }

   private static String lookup(Map<String, String> map, String number) {
      if (map != null && !map.isEmpty() && number != null && !number.isEmpty()) {
         String value = (String)map.get(number);
         if (value == null) {
            value = (String)map.get(number + "\u53f7\u7ebf");
         }

         if (value == null) {
            String lower = number.toLowerCase(Locale.ROOT);

            for(Entry<String, String> entry : map.entrySet()) {
               String key = entry.getKey() == null ? "" : ((String)entry.getKey()).trim().toLowerCase(Locale.ROOT);
               if (key.equals(lower) || key.equals(lower + "\u53f7\u7ebf")) {
                  value = (String)entry.getValue();
                  break;
               }
            }
         }

         return value;
      } else {
         return null;
      }
   }
}
