package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.decor.RailHeight;

import net.minecraft.block.*;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/** The facing points out of the staircase. Mirror reverses the rise, never the exterior supports. */
final class PerforatedRail extends BrtFitting {
    static final BooleanProperty ON_STAIR=BooleanProperty.of("on_stair");
    static final IntProperty SEGMENT=IntProperty.of("segment",0,6);
    private static final String[] MESH={"perforated","perforated_start","perforated_start_mirror",
            "perforated_middle","perforated_middle_mirror","perforated_end","perforated_end_mirror"};
    private static final VoxelShape[][] OUTLINE=new VoxelShape[14][4], GUARD=new VoxelShape[14][4];
    private final int fixed;
    static {
        for(int turn=0;turn<4;turn++)for(int index=0;index<14;index++) {
            int section=index%7,segment=(section+1)/2,dy=index>=7?-16:0;
            var shape=VoxelShapes.empty();
            for(int x=0;x<16;x+=2) {
                int along=section%2==1?x:14-x;
                int h=dy+StationStair.height(segment,along+2)+(segment==1?Math.max(0,along-10):segment==2?5:0);
                int floor=dy==0?0:-12+4*(along/4);
                shape=VoxelShapes.union(shape,box(turn,x,floor,.75,x+2,Math.max(floor+1,h+18),6.5));
            }
            OUTLINE[index][turn]=shape.simplify();
            GUARD[index][turn]=box(turn,0,dy,.75,16,dy==0 && section>=3 && section<=4?40:24,6.5);
        }
    }
    PerforatedRail(String kind) {
        super(kind);
        fixed=java.util.Arrays.asList(MESH).indexOf(kind);
        setDefaultState(getDefaultState().with(RailHeight.AUTO,false).with(ON_STAIR,false).with(SEGMENT,Math.max(0,fixed)));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder) {
        super.appendProperties(builder);builder.add(ON_STAIR,SEGMENT,RailHeight.AUTO);
    }
    private static Direction continuation(BlockView world, BlockPos p, Direction up) {
        var state=world.getBlockState(p);
        if(!(state.getBlock() instanceof PerforatedRail))return null;
        int part=state.get(SEGMENT);
        Direction edge=state.get(FACING);
        if(part==0)return edge.getAxis()!=up.getAxis()?edge:null;
        return (part%2==1?edge.rotateYClockwise():edge.rotateYCounterclockwise())==up?edge:null;
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        return choose(ctx,fixed);
    }
    static BlockState select(ItemPlacementContext ctx){return choose(ctx,-1);}
    private static BlockState choose(ItemPlacementContext ctx,int fixed){
        var w=ctx.getWorld();var p=ctx.getBlockPos();
        var flight=StationStair.flight(ctx,fixed<0?-1:(fixed+1)/2);
        Direction up=flight.up(),edge=ctx.getHorizontalPlayerFacing();
        if(ctx.getSide().getAxis().isHorizontal())edge=ctx.getSide().getOpposite();
        int segment=Math.max(fixed,0);
        if(fixed<0 && up!=null) {
            boolean end=flight.segment()==StationStair.END;
            Direction inherited=continuation(w,p.offset(up.getOpposite()).down(flight.mounted()?1:0),up);
            if(inherited==null && !end) {
                inherited=continuation(w,p.offset(up).up(),up);
                if(inherited==null)inherited=continuation(w,p.offset(up),up);
            }
            edge=inherited!=null?inherited:StationStair.edge(ctx,up,edge);
            segment=2*flight.segment()-(up==edge.rotateYClockwise()?1:0);
        } else if(fixed<0) {
            var bend=StationStair.bend(ctx,s->s.getBlock() instanceof PerforatedRail && s.get(SEGMENT)==0,false);
            if(bend!=null){
                var key=bend.inner()?"brt_perforated_inner_corner":"brt_perforated_corner";
                var block=net.minecraft.registry.Registries.BLOCK.get(new net.minecraft.util.Identifier("mtrlte",key));
                return RailHeight.place(block.getDefaultState(),ctx).with(FACING,bend.inner()?bend.b():bend.a().getOpposite());
            }
            for(Direction side:Direction.Type.HORIZONTAL) {
                var near=w.getBlockState(p.up().offset(side));
                if(!(near.getBlock() instanceof PerforatedRail) || !near.get(ON_STAIR))continue;
                var inherited=continuation(w,p.up().offset(side),side);
                if(inherited!=null){edge=inherited;break;}
            }
        } else if(up!=null) edge=fixed%2==1?up.rotateYCounterclockwise():up.rotateYClockwise();
        return RailHeight.place(net.minecraft.registry.Registries.BLOCK.get(new net.minecraft.util.Identifier("mtrlte","brt_"+MESH[segment])).getDefaultState(),ctx).with(FACING,edge).with(ON_STAIR,flight.mounted()).with(SEGMENT,segment);
    }
    String mesh(BlockState s){return MESH[s.get(SEGMENT)];}
    String mesh(BlockState state,BlockView world,BlockPos p) {
        int segment=state.get(SEGMENT);
        var edge=state.get(FACING);
        if(segment==1 || segment==2)return segment==1?"perforated_approach":"perforated_approach_mirror";
        if(segment>=3 && segment<=4 && state.get(ON_STAIR)) {
            boolean mirror=segment%2==0;
            var up=mirror?edge.rotateYCounterclockwise():edge.rotateYClockwise();
            if(StationStair.ascent(world.getBlockState(p.offset(up)))!=up)
                return mirror?"perforated_finish_mirror":"perforated_finish";
        }
        return mesh(state);
    }
    private static int index(BlockState s){return s.get(SEGMENT)+(s.get(ON_STAIR)?7:0);}
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos pos,ShapeContext ctx) {
        return RailHeight.shape(s,OUTLINE[index(s)][(s.get(FACING).getHorizontal()+2)%4]);
    }
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos pos,ShapeContext ctx) {
        return RailHeight.shape(s,GUARD[index(s)][(s.get(FACING).getHorizontal()+2)%4]);
    }
}
