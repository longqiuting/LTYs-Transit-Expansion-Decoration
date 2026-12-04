package dev.js.mtrheadlight.mixin.mtr;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(
   targets = {"mtr.block.BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase"}
)
public interface PsdDoorAccessor {
   @Accessor("open")
   int lte$openValue();
}
