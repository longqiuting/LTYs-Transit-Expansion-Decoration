package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdInteract;
import net.minecraft.block.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

import static dev.js.mtrheadlight.xiamen.CornerGlass.OPEN;

/** Shared column, collision and key rules for straight, independently hinged leaves. */
abstract class ManualGate extends ReturnWall implements XiamenPsdBlocks.LineAware {
    final boolean left;
    final float jamb;

    ManualGate(XiamenLine line,boolean low,boolean left,float jamb) {
        this(line,low,left,jamb,false);
    }
    ManualGate(XiamenLine line,boolean low,boolean left,float jamb,boolean shared) {
        super(line,low,shared?Settings.create().dynamicBounds():Settings.create());
        this.left=left;
        this.jamb=jamb;
        setDefaultState(getDefaultState().with(OPEN,false));
    }

    // Lighting may run while this chunk is still being built. The partial,
    // non-waterlogged panel always passes skylight, regardless of its neighbours.
    @Override public boolean isTransparent(BlockState state, BlockView world, BlockPos pos) { return true; }

    @Override public XiamenLine line() { return line; }

    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) {
        super.appendProperties(b);
        b.add(OPEN);
    }

    // OPEN changes over several writes. Ignore it and the local fascia lettering during neighbour updates.
    @Override boolean sameColumn(BlockState s,BlockState other,int part) {
        return other.isOf(this) && other.get(PART)==part
                && other.get(Properties.HORIZONTAL_FACING)==s.get(Properties.HORIZONTAL_FACING)
                && other.get(RAISED)==s.get(RAISED);
    }

    double closedDepth() { return jamb-.7; }

    Direction trackSide(BlockState state) { return state.get(Properties.HORIZONTAL_FACING); }

    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit) {
        if (!FangsuPsdInteract.mayOperate(player,player.getStackInHand(hand),p,
                trackSide(s),closedDepth())) return ActionResult.PASS;
        if (w.isClient) return ActionResult.SUCCESS;
        var bottom=p.down(s.get(PART));
        var base=w.getBlockState(bottom);
        if (!sameColumn(s,base,0)) return ActionResult.PASS;
        boolean open=!base.get(OPEN);
        for (int i=0;i<(low?2:3);i++) {
            var at=bottom.up(i);
            var part=w.getBlockState(at);
            if(sameColumn(s,part,i)) w.setBlockState(at,part.with(OPEN,open),NOTIFY_ALL);
        }
        w.playSound(null,bottom,open?SoundEvents.BLOCK_IRON_DOOR_OPEN:SoundEvents.BLOCK_IRON_DOOR_CLOSE,
                SoundCategory.BLOCKS,1,1);
        return ActionResult.CONSUME;
    }

    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx) {
        return getOutlineShape(s,w,p,ctx);
    }

    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx) {
        if (s.get(PART)==2) return super.getOutlineShape(s,w,p,ctx);
        int h=low && s.get(PART)==1?9:16;
        var f=s.get(Properties.HORIZONTAL_FACING);
        if(!s.get(OPEN)) return shape(f,0,jamb-1.42,16,jamb,h);
        double pin=left?jamb:16-jamb;
        return VoxelShapes.union(shape(f,left?0:pin,jamb-1.42,left?pin:16,jamb,h),
                shape(f,left?pin:pin-1.4,jamb,left?pin+1.4:pin,16,h));
    }

    static VoxelShape shape(Direction f,double x,double z,double u,double v,int h) {
        return switch(f) {
            case EAST -> createCuboidShape(16-v,0,x,16-z,h,u);
            case SOUTH -> createCuboidShape(16-u,0,16-v,16-x,h,16-z);
            case WEST -> createCuboidShape(z,0,16-u,v,h,16-x);
            default -> createCuboidShape(x,0,z,u,h,v);
        };
    }

    @Override public VoxelShape getCullingShape(BlockState s,BlockView w,BlockPos p) { return VoxelShapes.empty(); }
}
