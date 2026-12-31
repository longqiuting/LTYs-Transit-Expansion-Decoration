package dev.js.mtrheadlight.decor;

import net.minecraft.block.BlockState;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.shape.VoxelShape;

/** Shared by manual and automatic rail sections. Model and collision use the same support height. */
public final class RailHeight {
    private RailHeight() {}
    public static final BooleanProperty AUTO=BooleanProperty.of("auto_join");
    public static final BooleanProperty INNER=BooleanProperty.of("inner_turn");
    public static final BooleanProperty LOW=BooleanProperty.of("slab_mount");
    public static boolean bottom(BlockState s) {
        return s.contains(Properties.SLAB_TYPE) && s.get(Properties.SLAB_TYPE)==SlabType.BOTTOM;
    }
    public static boolean low(BlockState s) {return s.contains(LOW) && s.get(LOW);}
    public static BlockState place(BlockState s,ItemPlacementContext ctx) {
        return s.with(LOW,bottom(ctx.getWorld().getBlockState(ctx.getBlockPos().down())));
    }
    public static VoxelShape shape(BlockState s,VoxelShape original) {
        return low(s)?original.offset(0,-.5,0):original;
    }
}
