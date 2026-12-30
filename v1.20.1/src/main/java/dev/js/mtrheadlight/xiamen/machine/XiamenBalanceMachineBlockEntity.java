// 票务处理机的方块实体：上下两段各一个，不带数据，只当「这里要画一份原始模型」的锚点。
package dev.js.mtrheadlight.xiamen.machine;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;

/** The legacy entity ID and the half and facing properties are preserved. */
public class XiamenBalanceMachineBlockEntity extends BlockEntity {

    public XiamenBalanceMachineBlockEntity(final BlockPos pos, final BlockState state) {
        super(XiamenMachines.balanceEntityType(), pos, state == null ? Blocks.AIR.getDefaultState() : state);
    }
}
