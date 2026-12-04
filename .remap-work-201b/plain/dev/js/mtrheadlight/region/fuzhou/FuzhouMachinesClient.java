package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.machine.MachineConfigClient;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import mtr.client.ClientData;
import mtr.data.Route;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class FuzhouMachinesClient implements ClientModInitializer {
   public void onInitializeClient() {
      try {
         BlockEntityType<FuzhouMachineBlockEntity> type = FuzhouMachines.entityType();
         if (type != null) {
            BlockEntityRendererRegistry.register(type, FuzhouMachineRenderer::new);
            LteLog.LOGGER.info("[lte] fuzhou machine renderer registered");
         }
      } catch (Throwable var2) {
         LteLog.LOGGER.warn("[lte] fuzhou machine renderer unavailable", var2);
      }

      MachineConfigClient.init();
   }

   private static List<Integer> lineColors() {
      Set<Integer> colors = new LinkedHashSet();

      try {
         for(Route route : ClientData.ROUTES) {
            int rgb = route.color & 16777215;
            if (rgb != 0) {
               colors.add(rgb);
            }

            if (colors.size() >= 8) {
               break;
            }
         }
      } catch (Throwable var4) {
      }

      return new ArrayList(colors);
   }
}
