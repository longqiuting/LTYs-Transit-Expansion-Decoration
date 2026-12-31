package dev.js.mtrheadlight.decor;

import mtr.block.BlockEscalatorSide;
import mtr.block.BlockEscalatorStep;
import mtr.block.IBlock;
import mtr.item.ItemPSDAPGBase;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.property.Properties;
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

/** Each placement owns two treads and two balustrades. MTR drives the steps and brush cycle. */
public final class StationEscalator extends Item {
    private final boolean halfHeight, steel;
    private final int half;
    final EscalatorStep step;
    final EscalatorSide rail;

    StationEscalator(boolean lowered, boolean steel) {
        this(lowered?-1:0,steel);
    }
    private StationEscalator(int half,boolean steel){
        super(new Settings());
        this.half=half;
        this.halfHeight = half!=0;
        this.steel = steel;
        step = new EscalatorStep();
        rail = new EscalatorSide();
    }

    static StationEscalator register(boolean lowered) {
        return register(lowered,!lowered);
    }
    static StationEscalator register(boolean lowered,boolean steel) {
        return registerKit(new StationEscalator(lowered,steel));
    }
    static StationEscalator registerRaised(boolean steel){return registerKit(new StationEscalator(1,steel));}
    private static StationEscalator registerKit(StationEscalator kit){
        String id=(kit.half<0?"lowered_":kit.half>0?"raised_":"")+(kit.steel?"metal_":"")+"escalator";
        Registry.register(Registries.BLOCK, new Identifier("mtrlte", id + "_step"), kit.step);
        Registry.register(Registries.BLOCK, new Identifier("mtrlte", id + "_side"), kit.rail);
        Registry.register(Registries.ITEM, new Identifier("mtrlte", id), kit);
        return kit;
    }

    static boolean upper(Direction side,double hitY) {
        return side==Direction.DOWN || side!=Direction.UP && hitY>.5;
    }
    private Item pick() {
        if(!halfHeight)return this;
        Item shared=steel?DecorBlocks.loweredMetal:DecorBlocks.lowered;
        return shared==null?this:shared;
    }
    @Override public ActionResult useOnBlock(ItemUsageContext context) {
        if(!halfHeight)return place(context);
        boolean upper=upper(context.getSide(),context.getHitPos().y-context.getBlockPos().getY());
        StationEscalator kit=steel?(upper?DecorBlocks.raisedMetal:DecorBlocks.loweredMetal)
                :(upper?DecorBlocks.raised:DecorBlocks.lowered);
        return kit.place(context);
    }
    private ActionResult place(ItemUsageContext context) {
        World world = context.getWorld();
        Direction facing = context.getHorizontalPlayerFacing();
        BlockPos left = context.getBlockPos().offset(context.getSide());
        BlockPos right = left.offset(facing.rotateYClockwise());
        if (ItemPSDAPGBase.blocksNotReplaceable(context, 2, 2, null)) return ActionResult.FAIL;
        for (BlockPos p : new BlockPos[]{left, right, left.up(), right.up()}) {
            if (world.isOutOfHeightLimit(p) || !world.getWorldBorder().contains(p)
                    || context.getPlayer() != null && !world.canPlayerModifyAt(context.getPlayer(), p)) return ActionResult.FAIL;
        }
        BlockState next = world.getBlockState(left.offset(facing));
        if ((next.getBlock() instanceof BlockEscalatorStep || next.getBlock() instanceof BlockEscalatorSide) && next.get(Properties.HORIZONTAL_FACING) == facing.getOpposite()) {
            facing = facing.getOpposite();
            BlockPos swap = left;
            left = right;
            right = swap;
        }
        if (!world.isClient) {
            for (Block part : new Block[]{step, rail}) {
                BlockState state = part.getDefaultState().with(Properties.HORIZONTAL_FACING, facing);
                int y = part == step ? 0 : 1;
                world.setBlockState(left.up(y), state.with(IBlock.SIDE, IBlock.EnumSide.LEFT));
                world.setBlockState(right.up(y), state.with(IBlock.SIDE, IBlock.EnumSide.RIGHT));
            }
            // The last side placed may only touch a tread diagonally. Re-evaluate both
            // columns once, after all four pieces exist, including pre-existing MTR ends.
            for (BlockPos column : new BlockPos[]{left,right}) {
                for (int distance=-1;distance<=1;distance++) {
                    BlockPos near=column.offset(facing,distance);
                    if (!world.isChunkLoaded(near) || !world.isChunkLoaded(near.offset(facing)) || !world.isChunkLoaded(near.offset(facing,-1))) continue;
                    for (int y=-1;y<=2;y++) {
                        BlockPos at=near.up(y);
                        BlockState current=world.getBlockState(at);
                        if (!(current.getBlock() instanceof BlockEscalatorStep || current.getBlock() instanceof BlockEscalatorSide)
                                || current.get(Properties.HORIZONTAL_FACING).getAxis()!=facing.getAxis()) continue;
                        BlockState updated=current.getStateForNeighborUpdate(facing,world.getBlockState(at.offset(facing)),world,at,at.offset(facing));
                        if (updated!=current) world.setBlockState(at,updated,Block.NOTIFY_LISTENERS);
                    }
                }
            }
            if (context.getPlayer() == null || !context.getPlayer().isCreative()) context.getStack().decrement(1);
        }
        return ActionResult.success(world.isClient);
    }

    // Preserve existing offsets 0..8. A slab-to-slab joint meets at the midpoint;
    // a vanilla neighbour has a fixed edge and needs the full half-block adjustment.
    public static final net.minecraft.state.property.IntProperty BRIDGE=net.minecraft.state.property.IntProperty.of("bridge",0,24);
    public static double lift(int bridge,double t) {
        if(bridge>=9) {
            int k=bridge-9;
            double back=k<10?(k<5?-.25:.25):(k-10)/2*.5-.5;
            double front=k<10?(k%5-2)*.25:((k&1)==0?-.25:.25);
            return back+(front-back)*Math.max(0,Math.min(1,t));
        }
        double back=bridge>=6?(bridge==7?.5:bridge==8?-.5:0):bridge>=4?-.5:(bridge&2)!=0?.5:0;
        double front=bridge>=6?-.5:(bridge&1)!=0?.5:0;
        return back+(front-back)*Math.max(0,Math.min(1,t));
    }
    private static int level(BlockState s){return s.getBlock() instanceof EscalatorStep a?a.level():s.getBlock() instanceof EscalatorSide b?b.level():0;}
    public static double offset(BlockState state, BlockPos p,double x,double z) {
        Direction f=state.get(Properties.HORIZONTAL_FACING);
        double t=.5+(x-p.getX()-.5)*f.getOffsetX()+(z-p.getZ()-.5)*f.getOffsetZ();
        int bridge=state.get(BRIDGE);
        return .5*level(state)+lift(bridge,t)-
                (bridge!=0 && EscalatorStep.descendingEdge(state)?1-Math.max(0,Math.min(1,t)):0);
    }
    // Return the adjacent walking surface delta, measured in half blocks.
    private static int delta(BlockView world,BlockPos pos,BlockState s,int sign){
        var p=pos.offset(s.get(Properties.HORIZONTAL_FACING),sign);
        for(int i=0;i<3;i++){
            int dy=i==0?0:i==1?sign:-sign;
            var next=world.getBlockState(p.up(dy));
            if(matches(s,next))return 2*dy+level(next)-level(s);
        }
        return 99;
    }
    private static int edgeOffset(BlockView w,BlockPos pos,BlockState s,int sign) {
        Direction f=s.get(Properties.HORIZONTAL_FACING);
        BlockPos q=pos.offset(f,sign);
        for(int i=0;i<3;i++) {
            int dy=i==0?0:i==1?sign:-sign;
            BlockState n=w.getBlockState(q.up(dy));
            if(!matches(s,n))continue;
            int diff=2*dy+level(n)-level(s);
            // At a full rise plus a slab only the residual half needs bridging.
            if(diff==3*sign)diff=sign;
            if(Math.abs(diff)!=1)return 0;
            return n.contains(BRIDGE)?diff:2*diff;
        }
        return 0;
    }
    static BlockState connect(BlockView world,BlockPos pos,BlockState s) {
        if(!s.contains(BRIDGE))return s;
        int a=edgeOffset(world,pos,s,1),b=edgeOffset(world,pos,s,-1);
        if(Math.abs(b)==1)return s.with(BRIDGE,9+(b<0?0:5)+a+2);
        if(Math.abs(a)==1)return s.with(BRIDGE,19+b+2+(a<0?0:1));
        int back=b==2?2:b==-2?4:0;
        return s.with(BRIDGE,a==-2?6+back/2:back+(a==2?1:0));
    }
    public static Object mixedSection(BlockView world,BlockPos p,BlockState s) {
        Direction f=s.get(Properties.HORIZONTAL_FACING);
        boolean mixedRun=false;
        for(int side=-1;side<=1;side+=2)for(int dy=-1;dy<=1;dy++)
            if(mixed(s,world.getBlockState(p.offset(f,side).up(dy))))mixedRun=true;
        if(!mixedRun)return null;
        int a=delta(world,p,s,1),b=delta(world,p,s,-1);
        return EscalatorStep.section(Math.abs(a)<=1,Math.abs(b)<=1,a==2 || a==3,b==-2 || b==-3);
    }
    private static boolean mixed(BlockState s,BlockState n) {
        return s.getBlock()!=n.getBlock() && (ours(s.getBlock()) || ours(n.getBlock())) && matches(s,n);
    }
    private static boolean ours(Block b) { return b instanceof EscalatorStep || b instanceof EscalatorSide; }
    private static boolean matches(BlockState s,BlockState n) {
        return (s.getBlock() instanceof BlockEscalatorStep && n.getBlock() instanceof BlockEscalatorStep
                || s.getBlock() instanceof BlockEscalatorSide && n.getBlock() instanceof BlockEscalatorSide)
                && s.get(Properties.HORIZONTAL_FACING).getAxis()==n.get(Properties.HORIZONTAL_FACING).getAxis()
                && (s.get(Properties.HORIZONTAL_FACING)==n.get(Properties.HORIZONTAL_FACING))==(s.get(IBlock.SIDE)==n.get(IBlock.SIDE));
    }

    // SmoothLift indexes the registry by these class-name fragments and MTR property names.
    final class EscalatorStep extends BlockEscalatorStep {
        static Object section(boolean a,boolean b,boolean up,boolean down) {
            if (a && b) return EnumEscalatorOrientation.FLAT;
            if (up && down) return EnumEscalatorOrientation.SLOPE;
            if (up && b) return EnumEscalatorOrientation.TRANSITION_BOTTOM;
            if (a && down) return EnumEscalatorOrientation.TRANSITION_TOP;
            return b ? EnumEscalatorOrientation.LANDING_TOP : EnumEscalatorOrientation.LANDING_BOTTOM;
        }
        @Override protected void appendProperties(net.minecraft.state.StateManager.Builder<Block,BlockState> builder) {
            super.appendProperties(builder);
            if(halfHeight)builder.add(BRIDGE);
        }
        @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction dir,BlockState n,net.minecraft.world.WorldAccess w,BlockPos p,BlockPos near) {
            return connect(w,p,super.getStateForNeighborUpdate(s,dir,n,w,p,near));
        }
        int level(){return Math.min(half,0);}
        @Override public Item asItem() { return pick(); }

        // Direction, side and section are stored on the block. No world lookup is needed for shape caching.
        static boolean descendingEdge(BlockState s) {
            var section=s.get(ORIENTATION);
            return section==EnumEscalatorOrientation.TRANSITION_TOP || section==EnumEscalatorOrientation.SLOPE;
        }
        private final VoxelShape[][] ramps=new VoxelShape[25][8];
        private final VoxelShape[] profiles = new VoxelShape[6];
        EscalatorStep() {
            int dy = level()*8;
            for (Direction f : Direction.Type.HORIZONTAL) {
                if(halfHeight)for(int k=1;k<=24;k++) for(int slope=0;slope<=1;slope++) {
                    var shape=VoxelShapes.empty();
                    for(int z=0;z<16;z+=2){
                        double y=16+dy+16*lift(k,1-(z+1)/16.0)-slope*(z+1);
                        shape=VoxelShapes.union(shape,IBlock.getVoxelShapeByDirection(0,Math.min(0,y-1),z,16,y,z+2,f));
                    }
                    ramps[k][f.getHorizontal()+4*slope]=shape.simplify();
                }
                profiles[f.getHorizontal()] = VoxelShapes.union(Block.createCuboidShape(1,dy,1,15,dy+8,15),
                        IBlock.getVoxelShapeByDirection(1,dy+8,1,15,dy+15,8,f));
            }
            profiles[4] = Block.createCuboidShape(0,0,0,16,dy+15,16);
            profiles[5] = Block.createCuboidShape(1,0,1,15,dy+16,15);
        }

        @Override public VoxelShape getCollisionShape(BlockState s, BlockView w, BlockPos pos, ShapeContext ctx) {
            var section = s.get(ORIENTATION);
            if(halfHeight && s.get(BRIDGE)!=0)return ramps[s.get(BRIDGE)][s.get(FACING).getHorizontal()+(descendingEdge(s)?4:0)];
            if (section == EnumEscalatorOrientation.SLOPE || section == EnumEscalatorOrientation.TRANSITION_TOP)
                return profiles[s.get(FACING).getHorizontal()];
            return profiles[section == EnumEscalatorOrientation.FLAT || section == EnumEscalatorOrientation.TRANSITION_BOTTOM ? 4 : 5];
        }

        @Override public VoxelShape getOutlineShape(BlockState s, BlockView w, BlockPos pos, ShapeContext ctx) {
            if (!halfHeight) return super.getOutlineShape(s, w, pos, ctx);
            var section = s.get(ORIENTATION);
            if(halfHeight && s.get(BRIDGE)!=0)return ramps[s.get(BRIDGE)][s.get(FACING).getHorizontal()+(descendingEdge(s)?4:0)];
            if (section == EnumEscalatorOrientation.SLOPE || section == EnumEscalatorOrientation.TRANSITION_TOP)
                return VoxelShapes.union(Block.createCuboidShape(0,level()*8,0,16,8+level()*8,16),
                        IBlock.getVoxelShapeByDirection(0,8+level()*8,0,16,16+level()*8,8,s.get(FACING)));
            return Block.createCuboidShape(0,0,0,16,16+level()*8,16);
        }
    }

    final class EscalatorSide extends BlockEscalatorSide {
        private final java.util.Map<BlockState,VoxelShape> profiles = new java.util.IdentityHashMap<>();
        EscalatorSide() {
            // All nonzero ramps of a given facing and side share one collision profile per slope.
            var ramps=new java.util.HashMap<Integer,VoxelShape>();
            for(BlockState state:getStateManager().getStates()) {
                if(!halfHeight || state.get(BRIDGE)==0)profiles.put(state,buildShape(state));
                else {
                    int key=state.get(ORIENTATION).ordinal()*200+state.get(BRIDGE)*8+state.get(FACING).getHorizontal()*2+(state.get(SIDE)==IBlock.EnumSide.LEFT?1:0);
                    profiles.put(state,ramps.computeIfAbsent(key,k->buildShape(state)));
                }
            }
        }
        @Override protected void appendProperties(net.minecraft.state.StateManager.Builder<Block,BlockState> builder) {
            super.appendProperties(builder);
            if(halfHeight)builder.add(BRIDGE);
        }
        @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction dir,BlockState n,net.minecraft.world.WorldAccess w,BlockPos p,BlockPos near) {
            return connect(w,p,super.getStateForNeighborUpdate(s,dir,n,w,p,near));
        }
        int level(){return Math.min(half,0);}
        @Override public Item asItem() { return pick(); }

        @Override public ActionResult onUse(BlockState s, World w, BlockPos pos, PlayerEntity player, Hand hand, BlockHitResult hit) {
            BlockState below = w.getBlockState(pos.down());
            return below.isOf(step) ? step.onUse(below, w, pos.down(), player, hand, hit) : ActionResult.PASS;
        }

        @Override public VoxelShape getOutlineShape(BlockState s, BlockView w, BlockPos pos, ShapeContext ctx) {
            return profiles.get(s);
        }

        private VoxelShape buildShape(BlockState s) {
            var section = s.get(ORIENTATION);
            boolean left = s.get(SIDE) == IBlock.EnumSide.LEFT;
            Direction f = s.get(FACING);
            double x = left ? 0 : 11;
            int start = section == EnumEscalatorOrientation.LANDING_TOP ? (!steel ? 5 : 1) : 0;
            int end = section == EnumEscalatorOrientation.LANDING_BOTTOM ? (!steel ? 11 : 15) : 16;
            double dy = level()*8;
            int bridge=halfHeight?s.get(BRIDGE):0;
            if (bridge!=0 || section == EnumEscalatorOrientation.SLOPE || section == EnumEscalatorOrientation.TRANSITION_TOP
                    || section == EnumEscalatorOrientation.TRANSITION_BOTTOM) {
                VoxelShape result = VoxelShapes.empty();
                for (int z=0; z<16; z+=2) {
                    int rise = 7-z;
                    if (section == EnumEscalatorOrientation.TRANSITION_BOTTOM) rise = Math.max(0,rise);
                    if (section == EnumEscalatorOrientation.TRANSITION_TOP) rise = Math.min(0,rise);
                    if(bridge!=0) {
                        double t=1-(z+1)/16.0;
                        double back=EscalatorStep.descendingEdge(s)?-.5:0;
                        double front=section==EnumEscalatorOrientation.SLOPE || section==EnumEscalatorOrientation.TRANSITION_BOTTOM?.5:0;
                        rise=(int)Math.round(16*(lift(bridge,t)+back*(1-t)+front*t));
                    }
                    result = VoxelShapes.union(result, IBlock.getVoxelShapeByDirection(x,dy+rise-1,z,x+5,dy+rise+17,z+2,f));
                }
                return result;
            }
            return IBlock.getVoxelShapeByDirection(x,dy,start,x+5,dy+16,end,f);
        }

        @Override public VoxelShape getCollisionShape(BlockState s, BlockView w, BlockPos p, ShapeContext ctx) {
            return getOutlineShape(s,w,p,ctx);
        }
    }
}

