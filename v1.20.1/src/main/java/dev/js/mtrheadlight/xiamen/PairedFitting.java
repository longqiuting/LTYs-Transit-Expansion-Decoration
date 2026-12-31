package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.decor.RailHeight;

import net.minecraft.block.*;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import java.util.Map;

/** Placement always starts at the left half, including legacy right-hand stacks. Older single signs keep paired=false. */
final class PairedFitting extends BrtFitting {
    static final BooleanProperty PAIRED=BooleanProperty.of("paired");
    private PairedFitting mate;
    private final VoxelShape[] outline=new VoxelShape[4],barriers=new VoxelShape[4];
    PairedFitting(String kind) {
        super(kind);
        setDefaultState(getDefaultState().with(PAIRED,false));
        if(!sign)for(int turn=0;turn<4;turn++) {
            double x=right?15.2:.8;
            VoxelShape foot=box(turn,x-.7,0,2.4,x+.7,.26,13.6);
            outline[turn]=VoxelShapes.union(foot,box(turn,0,0,7.45,16,17.8,8.55));
            barriers[turn]=box(turn,0,0,7.45,16,24,8.55);
        }
    }
    void link(Map<String,PairedFitting> parts) {
        mate=java.util.Objects.requireNonNull(parts.get(kind.substring(0,kind.lastIndexOf('_'))+(right?"_left":"_right")));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) {
        super.appendProperties(b);b.add(PAIRED);
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext c) {
        return sign?super.getOutlineShape(s,w,p,c):RailHeight.shape(s,outline[(s.get(FACING).getHorizontal()+2)%4]);
    }
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos p,ShapeContext c) {
        return sign?super.getCollisionShape(s,w,p,c):RailHeight.shape(s,barriers[(s.get(FACING).getHorizontal()+2)%4]);
    }
    private BlockState half(Direction face) {return getDefaultState().with(FACING,face).with(PAIRED,true);}
    @Override public ItemStack getPickStack(BlockView view,BlockPos p,BlockState state) {
        return (right?mate:this).asItem().getDefaultStack();
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        if(right)return mate.getPlacementState(ctx);
        var f=ctx.getHorizontalPlayerFacing();
        var other=partner(ctx.getBlockPos(),f);
        var world=ctx.getWorld();
        var state=sign?half(f):RailHeight.place(half(f),ctx);
        if(!room(ctx,ctx.getBlockPos()) || !world.isChunkLoaded(other) || !room(ctx,other) || !world.canPlace(mate.half(f).with(RailHeight.LOW,state.get(RailHeight.LOW)),other,ShapeContext.absent()))return null;
        return state;
    }
    @Override public void onPlaced(World world,BlockPos p,BlockState s,LivingEntity player,ItemStack stack) {
        if(world.isClient || !s.get(PAIRED))return;
        var f=s.get(FACING);var other=partner(p,f);
        if(world.getBlockState(other).isAir() && world.setBlockState(other,mate.half(f).with(RailHeight.LOW,s.get(RailHeight.LOW)).with(REVERSE,s.get(REVERSE)),NOTIFY_ALL))return;
        if(world.getBlockState(p).isOf(this))world.setBlockState(p,Blocks.AIR.getDefaultState(),NOTIFY_ALL|SKIP_DROPS);
    }
    @Override public void onStateReplaced(BlockState s,World world,BlockPos p,BlockState next,boolean moved) {
        super.onStateReplaced(s,world,p,next,moved);
        if(world.isClient || next.isOf(this) || !s.get(PAIRED))return;
        var f=s.get(FACING);var other=partner(p,f);var second=world.getBlockState(other);
        if(second.isOf(mate) && second.get(PAIRED) && second.get(FACING)==f)
            world.setBlockState(other,Blocks.AIR.getDefaultState(),NOTIFY_ALL|SKIP_DROPS);
    }
}
