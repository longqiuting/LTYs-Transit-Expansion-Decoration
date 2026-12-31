package dev.js.mtrheadlight.decor;

import net.minecraft.block.*;
import net.minecraft.block.enums.SlabType;
import net.minecraft.fluid.*;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.*;
import static net.minecraft.state.property.Properties.SLAB_TYPE;
import static net.minecraft.state.property.Properties.WATERLOGGED;

/** Keep MTR platform identity, automatic door states and the first slab's facing when stacking. */
public final class PlatformSlab extends MarblePlatformBlock implements Waterloggable {
    public PlatformSlab(Settings settings) { this(settings,false); }
    PlatformSlab(Settings settings,boolean brt) {
        super(settings,brt);
        setDefaultState(getDefaultState().with(SLAB_TYPE,SlabType.BOTTOM).with(WATERLOGGED,false));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder) {
        super.appendProperties(builder);
        builder.add(SLAB_TYPE,WATERLOGGED);
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        var p=ctx.getBlockPos();
        var old=ctx.getWorld().getBlockState(p);
        if(old.isOf(this))return old.with(SLAB_TYPE,SlabType.DOUBLE).with(WATERLOGGED,false);
        var slab=Blocks.STONE_SLAB.getPlacementState(ctx);
        var platform=super.getPlacementState(ctx);
        return slab==null || platform==null?null:platform.with(SLAB_TYPE,slab.get(SLAB_TYPE)).with(WATERLOGGED,slab.get(WATERLOGGED));
    }
    @Override public boolean canReplace(BlockState state, ItemPlacementContext ctx) {
        if(!ctx.getStack().isOf(asItem()) || state.get(SLAB_TYPE)==SlabType.DOUBLE)return false;
        if(!ctx.canReplaceExisting())return true;
        var side=ctx.getSide();
        boolean upper=ctx.getHitPos().y-ctx.getBlockPos().getY()>.5;
        return state.get(SLAB_TYPE)==SlabType.BOTTOM ? side==Direction.UP || upper && side.getAxis().isHorizontal()
                : side==Direction.DOWN || !upper && side.getAxis().isHorizontal();
    }
    @Override public VoxelShape getOutlineShape(BlockState state,BlockView world,BlockPos pos,ShapeContext context) {
        if(brt)return curbShape(state,state.get(SLAB_TYPE));
        return Blocks.STONE_SLAB.getOutlineShape(state,world,pos,context);
    }
    @Override public FluidState getFluidState(BlockState state) {
        return state.get(WATERLOGGED)?Fluids.WATER.getStill(false):super.getFluidState(state);
    }
    @Override public boolean canFillWithFluid(BlockView world,BlockPos pos,BlockState state,Fluid fluid) {
        return state.get(SLAB_TYPE)!=SlabType.DOUBLE && Waterloggable.super.canFillWithFluid(world,pos,state,fluid);
    }
    @Override public boolean tryFillWithFluid(WorldAccess world,BlockPos pos,BlockState state,FluidState fluid) {
        return state.get(SLAB_TYPE)!=SlabType.DOUBLE && Waterloggable.super.tryFillWithFluid(world,pos,state,fluid);
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState state,Direction dir,BlockState next,WorldAccess world,BlockPos pos,BlockPos neighbor) {
        if(state.get(WATERLOGGED))world.scheduleFluidTick(pos,Fluids.WATER,Fluids.WATER.getTickRate(world));
        return super.getStateForNeighborUpdate(state,dir,next,world,pos,neighbor);
    }
}
