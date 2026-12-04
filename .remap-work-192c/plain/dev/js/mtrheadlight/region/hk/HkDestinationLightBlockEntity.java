package dev.js.mtrheadlight.region.hk;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class HkDestinationLightBlockEntity extends BlockEntity {
   public HkDestinationLightBlockEntity(BlockPos pos, BlockState state) {
      super(HkDestinationLights.entityType(), pos, state);
   }
}
