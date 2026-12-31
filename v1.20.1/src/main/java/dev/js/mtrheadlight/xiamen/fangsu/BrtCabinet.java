package dev.js.mtrheadlight.xiamen.fangsu;

import dev.js.mtrheadlight.decor.RailHeight;

import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyBlock;
import dev.js.mtrheadlight.xiamen.eyecandy.EyecandyEntry;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.WorldAccess;
import java.util.List;

/** Cabinets placed by a paired BRT door disappear with their leaf. Legacy cabinets remain independent. */
public final class BrtCabinet extends EyecandyBlock {
    static final BooleanProperty ATTACHED=BooleanProperty.of("attached");
    public BrtCabinet(Settings settings, EyecandyEntry entry, List<double[]> boxes) {
        super(settings,entry,boxes,true);
        setDefaultState(getDefaultState().with(ATTACHED,false).with(RailHeight.LOW,false));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) {
        super.appendProperties(b);
        b.add(ATTACHED,RailHeight.LOW);
    }
    @Override public BlockState getPlacementState(net.minecraft.item.ItemPlacementContext ctx) {
        return RailHeight.place(super.getPlacementState(ctx),ctx);
    }
    @Override public net.minecraft.util.shape.VoxelShape shapeFor(BlockState state) {
        return RailHeight.shape(state,super.shapeFor(state));
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState state,Direction direction,BlockState neighbor,
                                                          WorldAccess world,BlockPos pos,BlockPos neighborPos) {
        if(!state.get(ATTACHED)) return direction==Direction.DOWN
                ?state.with(RailHeight.LOW,RailHeight.bottom(neighbor)):state;
        Direction facing=state.get(FACING).getOpposite();
        boolean left=entry().key().endsWith("_right");
        if(direction!=(left?facing.rotateYClockwise():facing.rotateYCounterclockwise()))return state;
        if(neighbor.getBlock() instanceof FangsuPsdDoorBlock door && door.left==left && !BrtUpper.high(door)
                && RailHeight.low(neighbor)==RailHeight.low(state) && neighbor.get(FangsuPsdDoorBlock.PAIRED) && neighbor.get(FACING)==facing
                && neighbor.get(Properties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER
                && door.def().id().contains("_hqu_")==entry().key().contains("_hqu_"))return state;
        return Blocks.AIR.getDefaultState();
    }
}
