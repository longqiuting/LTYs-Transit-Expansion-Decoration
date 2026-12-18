package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public class MtrTicketMachineBlockEntity extends XiamenTicketMachineBlockEntity {
   public MtrTicketMachineBlockEntity(BlockPos pos, BlockState state) {
      super(RegionalMachines.ticketEntityType(), pos, state);
   }
}
