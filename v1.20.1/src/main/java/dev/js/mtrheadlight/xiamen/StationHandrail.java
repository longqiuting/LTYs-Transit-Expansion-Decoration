package dev.js.mtrheadlight.xiamen;

import net.minecraft.block.*;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/** A centred two-tube divider. The two ends are symmetric about the centreline. */
final class StationHandrail extends HorizontalFacingBlock {
    static final IntProperty SEGMENT=IntProperty.of("segment",0,3);
    static final BooleanProperty ON_STAIR=BooleanProperty.of("on_stair");
    private static final VoxelShape[][] SHAPES=new VoxelShape[8][4], GUARDS=new VoxelShape[8][4];
    static {
        for(int part=0;part<8;part++)for(int turn=0;turn<4;turn++) {
            int segment=part%4,dy=part>=4?-16:0;
            var shape=VoxelShapes.empty();
            for(int z=0;z<16;z+=2) {
                int bottom=part>=4?-4*(z/4):0;
                int top=19+dy+StationStair.height(segment,16-z);
                shape=VoxelShapes.union(shape,BrtFitting.box(turn,6.25,bottom,z,9.75,Math.max(top,bottom+1),z+2));
            }
            SHAPES[part][turn]=shape.simplify();
            GUARDS[part][turn]=BrtFitting.box(turn,6.25,dy,0,9.75,part==2?40:24,16);
        }
    }
    private final int mode;
    private StationHandrail(int mode) {
        super(Settings.create().strength(2).sounds(BlockSoundGroup.METAL).nonOpaque());
        this.mode=mode;
        setDefaultState(getDefaultState().with(SEGMENT,Math.max(0,mode)).with(ON_STAIR,false));
    }
    static Item register(String suffix,int mode) {
        Identifier id=new Identifier("mtrlte","station_handrail"+suffix);
        if(mode<0)return Registry.register(Registries.ITEM,id,new StationStair.Selector(ctx->{
            var flight=StationStair.flight(ctx,-1);
            String part=switch(flight.segment()){case 1->"start";case 2->"middle";case 3->"end";default->"flat";};
            return Registries.BLOCK.get(new Identifier("mtrlte","station_handrail_"+part)).getPlacementState(ctx);
        }));
        Block block=Registry.register(Registries.BLOCK,id,new StationHandrail(mode));
        return Registry.register(Registries.ITEM,id,new StationStair.RailItem(block));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){b.add(FACING,SEGMENT,ON_STAIR);}
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        var flight=StationStair.flight(ctx,mode);
        return getDefaultState().with(SEGMENT,flight.segment()).with(ON_STAIR,flight.mounted())
                .with(FACING,flight.up()==null?ctx.getHorizontalPlayerFacing():flight.up());
    }
    private static int index(BlockState s) {return s.get(SEGMENT)+(s.get(ON_STAIR)?4:0);}
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos p,ShapeContext c) {
        return GUARDS[index(s)][(s.get(FACING).getHorizontal()+2)%4];
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext c) {
        return SHAPES[index(s)][(s.get(FACING).getHorizontal()+2)%4];
    }
}
