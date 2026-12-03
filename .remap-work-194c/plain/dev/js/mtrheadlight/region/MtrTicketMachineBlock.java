package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class MtrTicketMachineBlock extends XiamenTicketMachineBlock {
   private static final double[] LOWER_BOX = new double[]{0.0D, 16.0D, 0.0D, 15.5D};
   private static final double[] UPPER_BOX = new double[]{0.0D, 16.0D, 0.0D, 15.5D};

   public MtrTicketMachineBlock(BlockBehaviour.Properties settings) {
      super(settings, LOWER_BOX, UPPER_BOX, "tooltip.mtrlte.ticket_machine_mtr");
   }

   protected String screenTitleKey() {
      return "screen.mtrlte.ticket_machine_mtr";
   }
}
