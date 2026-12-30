package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.fangsu.BrtUpper;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import static net.minecraft.state.property.Properties.HORIZONTAL_FACING;

/** The return and its fascia meet the straight panels on a 3.5/16 centre line. */
final class BrtEnd extends ManualGate {
    enum Kind { GATE, WALL, CORNER, CORNER_GATE }
    static final java.util.List<BrtEnd> parts=new java.util.ArrayList<>(7);
    static final double PIN=1.1, DEPTH=3.5, CORNER_PIN=4.9;
    final Kind kind;
    private final VoxelShape[][] sections=new VoxelShape[4][4];
    private BrtEnd(boolean left,Kind kind) {
        super(XiamenLine.L1,false,left,(float)PIN,true);
        this.kind=kind;
        for(var f:Direction.Type.HORIZONTAL){
            var shapes=sections[f.getHorizontal()];
            for(int i=0;i<4;i++)shapes[i]=section(f,moving() && (i&1)!=0,i>=2?8:16);
        }
    }
    boolean corner(){return kind==Kind.CORNER || kind==Kind.CORNER_GATE;}
    boolean moving(){return kind==Kind.GATE || kind==Kind.CORNER_GATE;}
    static void register() {
        for(Kind kind:Kind.values()) for(boolean left:new boolean[]{true,false}) {
            if(kind==Kind.WALL && !left)continue;
            String suffix=left?"_left":"_right";
            var id=new Identifier("mtrlte",switch(kind){
                case GATE -> "brt_end"+suffix;
                case WALL -> "brt_end_wall";
                case CORNER -> "brt_corner"+suffix;
                case CORNER_GATE -> "brt_corner_gate"+suffix;
            });
            var part=Registry.register(Registries.BLOCK,id,new BrtEnd(left,kind));
            registerItem(id,part);
            parts.add(part);
        }
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        for(int i=1;i<=3;i++)if(!BrtFitting.room(ctx,ctx.getBlockPos().up(i)))return null;
        return super.getPlacementState(ctx);
    }
    @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){
        super.onPlaced(w,p,s,placer,stack);
        BrtFitting.attach(w,p,s.get(HORIZONTAL_FACING));
    }
    @Override double closedDepth() { return DEPTH; }
    @Override Direction trackSide(BlockState state) {
        Direction f=state.get(HORIZONTAL_FACING);
        return !corner()?f:left?f.rotateYCounterclockwise():f.rotateYClockwise();
    }
    @Override BlockState aligned(ItemPlacementContext ctx) {
        var w=ctx.getWorld();var p=ctx.getBlockPos();
        Direction facing=ctx.getHorizontalPlayerFacing();
        for(Direction d:Direction.Type.HORIZONTAL){
            var other=w.getBlockState(p.offset(d));
            if(other.getBlock() instanceof BrtEnd end && other.get(PART)==0){
                var f=other.get(HORIZONTAL_FACING);
                if(end.corner() && d==f && !corner())return getDefaultState().with(HORIZONTAL_FACING,end.trackSide(other));
                if(f.getAxis()!=d.getAxis())facing=f;
            } else if(BrtUpper.extendedBase(other) && other.get(HORIZONTAL_FACING).getAxis()!=d.getAxis()){
                facing=other.get(HORIZONTAL_FACING);
            }
        }
        return getDefaultState().with(HORIZONTAL_FACING,facing);
    }
    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit) {
        if(s.get(PART)==2 && BrtFitting.hitsCover(w,p,hit))
            return w.getBlockState(p.up()).onUse(w,player,hand,hit.withBlockPos(p.up()));
        if(!moving())return ActionResult.PASS;
        if(corner()) {
            Direction f=s.get(HORIZONTAL_FACING);
            double depth=8-16*((hit.getPos().x-p.getX()-.5)*f.getOffsetX()+(hit.getPos().z-p.getZ()-.5)*f.getOffsetZ());
            if(depth<4.21)return ActionResult.PASS;
        }
        return super.onUse(s,w,p,player,hand,hit);
    }
    VoxelShape sideCover(Direction f,int fromY){
        return BrtFitting.box((f.getHorizontal()+2)%4,left?.4:10.4,fromY,5.6,left?5.6:15.6,16,16);
    }
    private VoxelShape section(Direction f,boolean open,int h) {
        var front=shape(f,corner()&&left?2.8:0,2.8,corner()&&!left?13.2:16,4.2,h);
        if(corner()){
            double x=left?DEPTH:16-DEPTH;
            var jamb=shape(f,x-.7,4.2,x+.7,CORNER_PIN,h);
            var panel=open?shape(f,left?x:x-(16-CORNER_PIN),CORNER_PIN-.58,left?x+(16-CORNER_PIN):x,CORNER_PIN+.58,h)
                    :shape(f,x-.58,CORNER_PIN,x+.58,16,h);
            return VoxelShapes.union(front,jamb,panel);
        }
        if(!open)return front;
        double pin=left?PIN:16-PIN;
        return VoxelShapes.union(shape(f,left?0:16-PIN,2.8,left?PIN:16,4.2,h),
                shape(f,pin-.6,DEPTH,pin+.6,DEPTH+16-PIN,h));
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx) {
        boolean upper=s.get(PART)==2;
        var leaf=sections[s.get(HORIZONTAL_FACING).getHorizontal()][(upper?2:0)+(s.get(CornerGlass.OPEN)?1:0)];
        return upper?BrtFitting.withCover(leaf,w,p):leaf;
    }
}
