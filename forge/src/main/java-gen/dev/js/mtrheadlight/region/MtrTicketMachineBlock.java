package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

public class MtrTicketMachineBlock extends XiamenTicketMachineBlock {
   private static final double[] LOWER_BOX = new double[]{0.0D, 16.0D, 0.0D, 15.5D};
   private static final double[] UPPER_BOX = new double[]{0.0D, 16.0D, 0.0D, 15.5D};
   public static final String DEFAULT_SCREEN_TEXT = "[\u552e\u7968/\u516b\u9054\u901a\u589e\u503c|Tickets/Octopus Add Value][\u53ef\u4f7f\u7528\u516b\u9054\u901a\u3001\u4e8c\u7dad\u78bc\u6216\u611f\u61c9\u5f0f\u5361\u4e58\u8eca|You can travel using Octopus,QR code or Contractless Bank Card]";

   public MtrTicketMachineBlock(Properties settings) {
      super(settings, LOWER_BOX, UPPER_BOX, "tooltip.mtrlte.ticket_machine_mtr");
   }

   protected String screenTitleKey() {
      return "screen.mtrlte.ticket_machine_mtr";
   }

   public boolean hasLedScreen() {
      return true;
   }

   public String defaultScreenText() {
      return "[\u552e\u7968/\u516b\u9054\u901a\u589e\u503c|Tickets/Octopus Add Value][\u53ef\u4f7f\u7528\u516b\u9054\u901a\u3001\u4e8c\u7dad\u78bc\u6216\u611f\u61c9\u5f0f\u5361\u4e58\u8eca|You can travel using Octopus,QR code or Contractless Bank Card]";
   }

   public int defaultDisplayMode() {
      return 2;
   }

   public int defaultTextColor() {
      return 16777215;
   }

   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new MtrTicketMachineBlockEntity(pos, state);
   }
}
