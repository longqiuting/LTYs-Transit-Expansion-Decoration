package dev.js.mtrheadlight.security;

import net.minecraft.block.*;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.*;
import net.minecraft.world.*;

/** Two adjacent lanes form a single inspection bay with one passenger and one timer. */
final class WideAirportGate extends AirportGate {
    static final BooleanProperty SECOND=BooleanProperty.of("second");
    static boolean second(BlockState s){return s.contains(SECOND) && s.get(SECOND);}
    WideAirportGate(){setDefaultState(getDefaultState().with(SECOND,false));}
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){super.appendProperties(b);b.add(SECOND);}
    static BlockPos cell(BlockPos origin,Direction f,int i){return origin.offset(f.rotateYClockwise(),i/2).offset(f.getOpposite(),i%2);}
    static BlockState part(BlockState s,int i){return s.with(SECOND,i>=2).with(REAR,i%2!=0);}
    static boolean matches(BlockState s,BlockState next,int i){return next.isOf(s.getBlock()) && next.get(FACING)==s.get(FACING)
            && second(next)==(i>=2) && next.get(REAR)==(i%2!=0);}
    @Override public BlockState getPlacementState(ItemPlacementContext c){
        var w=c.getWorld();var f=c.getHorizontalPlayerFacing().getOpposite();var s=getDefaultState().with(FACING,f);
        for(int i=1;i<4;i++){
            var q=cell(c.getBlockPos(),f,i);
            if(!w.isChunkLoaded(q)||!w.getWorldBorder().contains(q)||!w.getBlockState(q).isAir()
                    || c.getPlayer()!=null && !w.canPlayerModifyAt(c.getPlayer(),q) || !w.canPlace(part(s,i),q,ShapeContext.absent()))return null;
        }
        return s;
    }
    @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){
        if(w.isClient || second(s) || s.get(REAR))return;
        for(int i=1;i<4;i++){
            var q=cell(p,s.get(FACING),i);
            if(!w.getBlockState(q).isAir() || !w.setBlockState(q,part(s,i),NOTIFY_ALL)){
                w.breakBlock(p,!(placer instanceof PlayerEntity pe && pe.isCreative()));return;
            }
        }
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction d,BlockState next,WorldAccess w,BlockPos p,BlockPos q){
        Direction f=s.get(FACING);
        if(d==(second(s)?f.rotateYCounterclockwise():f.rotateYClockwise()))
            return matches(s,next,(second(s)?0:2)+(s.get(REAR)?1:0))?s:Blocks.AIR.getDefaultState();
        return super.getStateForNeighborUpdate(s,d,next,w,p,q);
    }
    @Override public void onBreak(World w,BlockPos p,BlockState s,PlayerEntity player){
        if(!w.isClient && second(s) && player.isCreative()){
            var q=controller(s,p);if(matches(s,w.getBlockState(q),0))w.setBlockState(q,Blocks.AIR.getDefaultState(),NOTIFY_ALL|SKIP_DROPS);
        }
        super.onBreak(w,p,s,player);
    }
    private static VoxelShape shape(BlockState s,boolean collision,boolean closed){
        boolean right=second(s),back=s.get(REAR);var f=s.get(FACING);double z=back?EXIT-16:ENTRANCE;
        var frame=box(f,right?13.7:0,0,0,right?16:2.3,collision?24:16,16);
        if(!collision && !back && !right)frame=VoxelShapes.union(frame,box(f,0,16,7.4,2.4,27,10.6));
        return closed?VoxelShapes.union(frame,box(f,right?0:2.2,collision?0:2,z-.12,right?13.8:16,collision?32:14,z+.12)):frame;
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext c){return shape(s,false,!raised(s.get(REAR),s.get(SIGNAL)));}
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos p,ShapeContext c){
        boolean pass=raised(s.get(REAR),s.get(SIGNAL));
        if(pass && s.get(REAR))pass=c instanceof EntityShapeContext ec && ec.getEntity() instanceof PlayerEntity player
                && w.getBlockEntity(controller(s,p)) instanceof AirportGateEntity gate && gate.permits(player);
        return shape(s,true,!pass);
    }
}
