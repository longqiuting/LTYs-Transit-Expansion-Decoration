package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.machine.MachineConfigClient;
import dev.js.mtrheadlight.region.MtrTicketMachineRenderer;
import dev.js.mtrheadlight.region.RegionalMachines;
import dev.js.mtrheadlight.forge.platform.ClientInit;
import dev.js.mtrheadlight.forge.platform.Renderers;

public final class XiamenMachinesClient implements ClientInit {
   public void onInitializeClient() {
      MachineConfigClient.init();

      try {
         Renderers.ber(XiamenMachines.balanceEntityType(), XiamenBalanceMachineRenderer::new);
         LteLog.LOGGER.info("[lte] balance machine renderer registered: {} (rawmodels)", XiamenBalanceMachineRenderer.class.getSimpleName());
         Renderers.ber(XiamenMachines.ticketEntityType(), XiamenTicketMachineRenderer::new);
         LteLog.LOGGER.info("[lte] xiamen ticket machine renderer registered: {} (rawmodels + screen text)", XiamenTicketMachineRenderer.class.getSimpleName());
         Renderers.ber(RegionalMachines.ticketEntityType(), MtrTicketMachineRenderer::new);
         LteLog.LOGGER.info("[lte] mtr ticket machine renderer registered: {} (rawmodels + screen text)", MtrTicketMachineRenderer.class.getSimpleName());
      } catch (Throwable var2) {
         LteLog.LOGGER.error("[lte] could not register the balance machine renderer", var2);
      }

   }
}
