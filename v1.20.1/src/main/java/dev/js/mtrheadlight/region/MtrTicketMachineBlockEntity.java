// 港铁新售票机的方块实体：复用厦门售票机的屏幕配置（文字 / 滚动 / 对齐）。
package dev.js.mtrheadlight.region;

import dev.js.mtrheadlight.xiamen.machine.XiamenTicketMachineBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;

public class MtrTicketMachineBlockEntity extends XiamenTicketMachineBlockEntity {

    public MtrTicketMachineBlockEntity(final BlockPos pos, final BlockState state) {
        super(RegionalMachines.ticketEntityType(), pos, state);
    }
}
