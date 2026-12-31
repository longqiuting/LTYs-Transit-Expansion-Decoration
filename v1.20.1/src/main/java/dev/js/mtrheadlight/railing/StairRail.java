package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.decor.RailHeight;

import dev.js.mtrheadlight.xiamen.StationStair;
import net.minecraft.block.*;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/** Fixed left/right sections keep their original free-standing model away from stairs. */
final class StairRail extends RailingWallBlock {
    private static final BooleanProperty ON_STAIR=BooleanProperty.of("on_stair");
    private static final BooleanProperty AT_FOOT=BooleanProperty.of("at_foot");
    private final boolean mirror, start;
    private final VoxelShape[] levelOutline=new VoxelShape[4], levelBarrier=new VoxelShape[4];

    StairRail(Settings settings,double[][] boxes,boolean mirror,boolean start){
        super(settings,boxes);this.mirror=mirror;this.start=start;
        if(start) for(var direction:net.minecraft.util.math.Direction.Type.HORIZONTAL){
            int index=direction.getHorizontal();
            var box=boxes[0];
            levelOutline[index]=rotate(new double[][]{{box[0],0,0,box[3],22,16}},direction);
            levelBarrier[index]=rotate(new double[][]{{box[0],0,0,box[3],24,16}},direction);
        }

        setDefaultState(getDefaultState().with(ON_STAIR,false).with(AT_FOOT,false));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){super.appendProperties(b);b.add(ON_STAIR,AT_FOOT);}
    @Override public BlockState getPlacementState(ItemPlacementContext ctx){
        var p=ctx.getBlockPos();
        var world=ctx.getWorld();
        var up=StationStair.ascent(world.getBlockState(p.down()));
        boolean mounted=up!=null;
        if(!mounted && start)up=StationStair.flight(ctx,StationStair.START).up();
        if(up==null)return super.getPlacementState(ctx);
        // The first tread is one block up from the start on the landing.
        boolean foot=!mounted || StationStair.ascent(world.getBlockState(p.down(2).offset(up.getOpposite())))!=up;
        return RailHeight.place(getDefaultState(),ctx).with(ON_STAIR,mounted).with(AT_FOOT,foot)
                .with(FACING,mirror?up.rotateYClockwise():up.rotateYCounterclockwise());
    }
    static final class Landing extends RailingWallBlock {
        private final boolean mirror;
        Landing(Settings settings,double[][] boxes,boolean mirror){super(settings,boxes);this.mirror=mirror;}
        @Override public BlockState getPlacementState(ItemPlacementContext ctx){
            var up=StationStair.flight(ctx,StationStair.END).up();
            return up==null?super.getPlacementState(ctx):RailHeight.place(getDefaultState(),ctx)
                    .with(FACING,mirror?up.rotateYClockwise():up.rotateYCounterclockwise());
        }
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext c){
        var shape=super.getOutlineShape(s,w,p,c);return s.get(ON_STAIR)?shape.offset(0,-.75,0):
                start && s.get(AT_FOOT)?RailHeight.shape(s,levelOutline[s.get(FACING).getHorizontal()]):shape;
    }
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos p,ShapeContext c){
        if(start && !s.get(ON_STAIR) && s.get(AT_FOOT))return RailHeight.shape(s,levelBarrier[s.get(FACING).getHorizontal()]);
        var shape=super.getCollisionShape(s,w,p,c);return s.get(ON_STAIR)?shape.offset(0,-1,0):shape;
    }
}
