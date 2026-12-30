package dev.js.mtrheadlight.xiamen;

import mtr.block.IBlock;
import mtr.block.BlockPSDTop;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdInteract;
import net.minecraft.block.*;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.*;
import static net.minecraft.state.property.Properties.HORIZONTAL_FACING;

/** One manual leaf in the main PSD run. Only the fascia can pair with the next column. */
final class EscapeDoor extends ManualGate {
    static final BooleanProperty JOINED=BooleanProperty.of("joined");

    static final BooleanProperty OUTER=BooleanProperty.of("outer");
    static final float PIVOT=1.25f, JAMB=.78f;
    final boolean wide;

    static EscapeDoor register(XiamenLine line,boolean low,boolean left,boolean wide) {
        String prefix=(low?"apg_":"psd_")+(wide?"escape_wide_":"escape_");
        var id=new Identifier("mtrlte",line.id(prefix)+(left?"_left":"_right"));
        var block=Registry.register(Registries.BLOCK,id,new EscapeDoor(line,low,left,wide));
        registerItem(id,block);
        return block;
    }

    private EscapeDoor(XiamenLine line,boolean low,boolean left,boolean wide) {
        super(line,low,left,PIVOT,wide);
        this.wide=wide;
        setDefaultState(getDefaultState().with(JOINED,false).with(OUTER,false).with(BlockPSDTop.ARROW_DIRECTION,0));
    }

    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) {
        super.appendProperties(b);
        b.add(JOINED,OUTER,BlockPSDTop.ARROW_DIRECTION);
    }

    @Override BlockState aligned(ItemPlacementContext ctx) {
        var pos=ctx.getBlockPos();
        // Prefer the matching half even when placed from the opposite side of the tracks.
        Direction facing=ctx.getHorizontalPlayerFacing();
        for (Direction d : Direction.Type.HORIZONTAL) {
            var n=ctx.getWorld().getBlockState(pos.offset(d));
            if (n.getBlock() instanceof EscapeDoor other && other.line==line && other.low==low && other.wide==wide && n.get(PART)==0
                    && other.left!=left && other.towardMate(n)==d.getOpposite()) {
                facing=n.get(HORIZONTAL_FACING);
                break;
            }
            if (n.getBlock() instanceof EscapeDoor gate && gate.line==line && gate.low==low && n.get(PART)==0
                    && n.get(HORIZONTAL_FACING).getAxis()!=d.getAxis()) facing=n.get(HORIZONTAL_FACING);
            if ((low ? n.getBlock() instanceof XiamenPsdBlocks.ApgGlass || n.getBlock() instanceof XiamenPsdBlocks.ApgDoor
                    || n.getBlock() instanceof XiamenPsdBlocks.ApgEnd : n.getBlock() instanceof XiamenPsdBlocks.Glass || n.getBlock() instanceof XiamenPsdBlocks.Door
                    || n.getBlock() instanceof XiamenPsdBlocks.GlassEnd) && XiamenObjects.lineOf(n.getBlock())==line
                    && n.get(IBlock.HALF)==DoubleBlockHalf.LOWER && n.get(HORIZONTAL_FACING).getAxis()!=d.getAxis())
                facing=n.get(HORIZONTAL_FACING);
        }
        return getDefaultState().with(HORIZONTAL_FACING,facing);
    }

    int panelPart() { return low?1:2; }

    // Escape fascias never use the return wall's raised mounting. On wide leaves this
    // bit identifies the shared centre column, which owns no item and drops nothing.
    boolean center(BlockState s) { return wide && s.get(RAISED); }

    private boolean matching(BlockState a,BlockState b,boolean middle) {
        return b.getBlock() instanceof EscapeDoor d && d.line==line && d.low==low && d.wide
                && d.center(b)==middle && a.get(PART).equals(b.get(PART)) && a.get(HORIZONTAL_FACING)==b.get(HORIZONTAL_FACING);
    }
    BlockPos ownerPos(BlockState s,BlockPos p,boolean l) {
        return p.offset(s.get(HORIZONTAL_FACING).rotateYClockwise(),l?-1:1);
    }
    BlockState owner(BlockView w,BlockState s,BlockPos p,boolean l) {
        var n=w.getBlockState(ownerPos(s,p,l));
        return matching(s,n,false) && ((EscapeDoor)n.getBlock()).left==l ? n : null;
    }

    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        var state=super.getPlacementState(ctx);
        if (!wide || state==null) return state;
        var w=ctx.getWorld();
        var base=ctx.getBlockPos().offset(towardMate(state));
        boolean shared=matching(state,w.getBlockState(base),true);
        for(int i=0;i<=panelPart();i++) {
            var at=base.up(i);
            if (w.isOutOfHeightLimit(at) || !w.getWorldBorder().contains(at)
                    || ctx.getPlayer()!=null && !w.canPlayerModifyAt(ctx.getPlayer(),at)) return null;
            var n=w.getBlockState(at);
            if (shared ? !matching(state.with(PART,i),n,true) : !n.isAir()) return null;
            // Test only this leaf's half. The other half can already be occupied.
            Direction facing=state.get(HORIZONTAL_FACING);
            var slice=shape(facing,left?0:8,i==2?0:2,left?8:16,i==2?6:4,low&&i==1?9:16);
            if (!w.doesNotIntersectEntities(null,slice.offset(at.getX(),at.getY(),at.getZ()))) return null;
        }
        return state;
    }

    @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack) {
        super.onPlaced(w,p,s,placer,stack);
        if (!wide || center(s)) return;
        BlockPos mid=p.offset(towardMate(s));
        if (w.getBlockState(mid).isAir()) {
            var shared=s.with(RAISED,true);
            w.setBlockState(mid,shared,NOTIFY_ALL);
            super.onPlaced(w,mid,shared,placer,stack);
        }
    }

    Direction towardMate(BlockState s) {
        Direction f=s.get(HORIZONTAL_FACING);
        return left?f.rotateYClockwise():f.rotateYCounterclockwise();
    }

    BlockState withSide(BlockState s,IBlock.EnumSide side) {
        boolean one=side==IBlock.EnumSide.LEFT || side==IBlock.EnumSide.RIGHT;
        return s.with(JOINED,one).with(OUTER,side==IBlock.EnumSide.MIDDLE || one && left!=(side==IBlock.EnumSide.LEFT));
    }

    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction d,BlockState n,
                                                          WorldAccess w,BlockPos p,BlockPos near) {
        if (wide && s.get(PART)==0 && !d.getAxis().isVertical() && d.getAxis()!=s.get(HORIZONTAL_FACING).getAxis()) {
            if (center(s)) {
                if (owner(w,s,p,true)==null && owner(w,s,p,false)==null) return Blocks.AIR.getDefaultState();
            } else if (d==towardMate(s) && !matching(s,n,true)) return Blocks.AIR.getDefaultState();
        }
        if (s.get(PART)==panelPart() && d.getAxis()!=s.get(HORIZONTAL_FACING).getAxis() && !d.getAxis().isVertical()
                && !PanelPair.compatible(s,n)) {
            int sign=d==s.get(HORIZONTAL_FACING).rotateYClockwise()?1:-1;
            return withSide(s,PanelPair.edge(PanelPair.side(s),sign,false));
        }
        return super.getStateForNeighborUpdate(s,d,n,w,p,near);
    }

    @Override double closedDepth() { return 3; }

    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit) {
        int part=s.get(PART);
        var stack=player.getStackInHand(hand);
        boolean fascia=part==2 || low && part==1 && hit.getPos().y-p.getY()>(line==XiamenLine.FZ?4.75/16:.21875);
        if (stack.isOf(mtr.Items.BRUSH.get()) && (fascia || player.isSneaking()
                || !FangsuPsdInteract.mayOperate(player,stack,p,s.get(HORIZONTAL_FACING),closedDepth())))
            return PanelPair.brush(w,p.up(panelPart()-part),player,hit,fascia);
        if (part==2) return ActionResult.PASS;
        if (!center(s)) return super.onUse(s,w,p,player,hand,hit);
        var right=s.get(HORIZONTAL_FACING).rotateYClockwise();
        boolean l=(hit.getPos().x-p.getX()-.5)*right.getOffsetX()+(hit.getPos().z-p.getZ()-.5)*right.getOffsetZ()<0;
        var leaf=owner(w,s,p,l);
        return leaf==null ? ActionResult.PASS : leaf.onUse(w,player,hand,hit.withBlockPos(ownerPos(s,p,l)));
    }

    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx) {
        Direction f=s.get(HORIZONTAL_FACING);
        if (s.get(PART)==2) {
            if (!center(s)) return CornerGlass.edge(f,6,16);
            boolean l=owner(w,s,p,true)!=null,r=owner(w,s,p,false)!=null;
            return !l&&!r ? VoxelShapes.empty() : shape(f,l?0:8,0,r?16:8,6,16);
        }
        int h=low && s.get(PART)==1?9:16;
        if (center(s)) {
            var a=owner(w,s,p,true);
            var b=owner(w,s,p,false);
            boolean l=a!=null && !a.get(CornerGlass.OPEN),r=b!=null && !b.get(CornerGlass.OPEN);
            return !l&&!r ? VoxelShapes.empty() : shape(f,l?0:8,2,r?16:8,4,h);
        }
        if (!s.get(CornerGlass.OPEN)) return shape(f,0,2,16,4,h);
        double x=left?PIVOT:16-PIVOT;
        return VoxelShapes.union(shape(f,left?0:x,2,left?x:16,4,h),
                shape(f,x-1,2,x+1,(wide?27:19)-PIVOT,h));
    }
}
