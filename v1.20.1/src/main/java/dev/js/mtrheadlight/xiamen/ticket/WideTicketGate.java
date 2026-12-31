package dev.js.mtrheadlight.xiamen.ticket;

import mtr.block.IBlock;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.*;
import net.minecraft.world.*;

/** One reader, two occupied blocks. Only the half containing the reader owns state and ticks. */
final class WideTicketGate extends XiamenTicketGate {
    static final BooleanProperty LEFT=BooleanProperty.of("left");
    WideTicketGate(boolean in,String model){super(in,model);setDefaultState(getDefaultState().with(LEFT,false));}
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){super.appendProperties(b);b.add(LEFT);}
    private static Direction other(BlockState s){return s.get(LEFT)?s.get(FACING).rotateYClockwise():sideOf(s.get(FACING));}
    private static boolean pair(BlockState a,BlockState b){return b.isOf(a.getBlock()) && a.get(LEFT)!=b.get(LEFT) && a.get(FACING)==b.get(FACING);}
    @Override public BlockState getPlacementState(ItemPlacementContext c){
        var state=super.getPlacementState(c);var w=c.getWorld();var q=c.getBlockPos().offset(other(state));
        if(!w.isChunkLoaded(q) || !w.getWorldBorder().contains(q) || !w.getBlockState(q).isAir()
                || c.getPlayer()!=null && !w.canPlayerModifyAt(c.getPlayer(),q)
                || !w.canPlace(state.with(LEFT,true),q,ShapeContext.absent()))return null;
        return state;
    }
    @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){
        if(w.isClient || s.get(LEFT))return;
        var q=p.offset(other(s));
        if(!w.getBlockState(q).isAir() || !w.setBlockState(q,s.with(LEFT,true),NOTIFY_ALL)){
            w.breakBlock(p,!(placer instanceof PlayerEntity pe && pe.isCreative()));return;
        }
        super.onPlaced(w,p,s,placer,stack);
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction d,BlockState next,WorldAccess w,BlockPos p,BlockPos q){
        if(d!=other(s))return s;
        if(!pair(s,next))return Blocks.AIR.getDefaultState();
        return s.get(LEFT)?s.with(OPEN,next.get(OPEN)):s;
    }
    @Override public void onBreak(World w,BlockPos p,BlockState s,PlayerEntity player){
        var q=p.offset(other(s));
        if(!w.isClient && player.isCreative() && s.get(LEFT) && pair(s,w.getBlockState(q)))w.setBlockState(q,Blocks.AIR.getDefaultState(),NOTIFY_ALL|SKIP_DROPS);
        super.onBreak(w,p,s,player);
    }
    @Override public BlockEntity createBlockEntity(BlockPos p,BlockState s){return s.get(LEFT)?null:super.createBlockEntity(p,s);}
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext c){
        return s.get(LEFT)?IBlock.getVoxelShapeByDirection(0,0,-4.1,4,18,20.1,s.get(FACING)):super.getOutlineShape(s,w,p,c);
    }
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos p,ShapeContext c){
        if(!s.get(LEFT))return super.getCollisionShape(s,w,p,c);
        var shell=IBlock.getVoxelShapeByDirection(0,0,-4.1,4,24,20.1,s.get(FACING));
        return s.get(OPEN).isOpen()?shell:VoxelShapes.union(shell,IBlock.getVoxelShapeByDirection(0,0,7,16,24,9,s.get(FACING)));
    }
    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity pe,Hand h,BlockHitResult hit){
        if(!s.get(LEFT))return super.onUse(s,w,p,pe,h,hit);
        var q=p.offset(other(s));var main=w.getBlockState(q);
        return pair(s,main)?super.onUse(main,w,q,pe,h,hit):ActionResult.PASS;
    }
    @Override public void onEntityCollision(BlockState s,World w,BlockPos p,Entity e){
        if(w.isClient || !(e instanceof PlayerEntity))return;
        // A player straddling the seam touches both cells, but their centre belongs to just one.
        if(e.getBlockX()!=p.getX() || e.getBlockZ()!=p.getZ())return;
        var q=p.offset(other(s));var mate=w.getBlockState(q);
        if(pair(s,mate))super.onEntityCollision(s.get(LEFT)?mate:s,w,s.get(LEFT)?q:p,e);
    }
}
