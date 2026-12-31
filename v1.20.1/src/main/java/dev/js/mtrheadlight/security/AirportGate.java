package dev.js.mtrheadlight.security;

import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/** Two physical cells, one inspection controller. FACING points toward arriving passengers. */
public class AirportGate extends HorizontalFacingBlock implements BlockEntityProvider {
    static final int IDLE=0, OPEN=1, ALERT=2, SCAN=3;
    static final IntProperty SIGNAL=IntProperty.of("signal",IDLE,SCAN);
    static final BooleanProperty REAR=BooleanProperty.of("rear");
    static final double ENTRANCE=9.6, EXIT=26;
    private static final VoxelShape[][] SHAPES=new VoxelShape[8][4];
    static {
        for (Direction facing:Direction.Type.HORIZONTAL) for(int back=0;back<2;back++) {
            var set=SHAPES[facing.getHorizontal()+4*back];
            double gate=back==0?ENTRANCE:EXIT-16;
            VoxelShape shell=VoxelShapes.empty();
            for(double x:new double[]{0,13.8}) shell=VoxelShapes.union(shell,box(facing,x,0,0,x+2.2,16,16));
            set[0]=shell;
            if(back==0)set[0]=VoxelShapes.union(set[0],box(facing,0,16,7.4,2.4,27,10.6));
            set[1]=VoxelShapes.union(set[0],box(facing,2.2,2,gate-.1,13.8,14,gate+.1));
            set[2]=VoxelShapes.union(box(facing,0,0,0,2.3,24,16),box(facing,13.7,0,0,16,24,16));
            set[3]=VoxelShapes.union(set[2],box(facing,2.3,0,gate-.12,13.7,32,gate+.12));
        }
    }
    static VoxelShape box(Direction f,double x,double y,double z,double X,double Y,double Z) {
        return switch(f) {
            case EAST -> createCuboidShape(16-Z,y,x,16-z,Y,X);
            case SOUTH -> createCuboidShape(16-X,y,16-Z,16-x,Y,16-z);
            case WEST -> createCuboidShape(z,y,16-X,Z,Y,16-x);
            default -> createCuboidShape(x,y,z,X,Y,Z);
        };
    }
    AirportGate() {
        super(AbstractBlock.Settings.create().mapColor(MapColor.IRON_GRAY).strength(3.5F)
                .sounds(BlockSoundGroup.METAL).requiresTool().nonOpaque().dynamicBounds());
        setDefaultState(getDefaultState().with(FACING,Direction.NORTH).with(REAR,false).with(SIGNAL,IDLE));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder) { builder.add(FACING,REAR,SIGNAL); }
    static BlockPos controller(BlockState s,BlockPos p) { var f=s.get(FACING);
        if(WideAirportGate.second(s))p=p.offset(f.rotateYCounterclockwise());
        return s.get(REAR)?p.offset(f):p; }
    static boolean pair(BlockState s,BlockState other) {
        return WideAirportGate.second(s)==WideAirportGate.second(other) && other.isOf(s.getBlock()) && other.get(REAR)!=s.get(REAR) && other.get(FACING)==s.get(FACING);
    }
    static boolean raised(boolean back,int signal) { return back?signal==OPEN:signal==IDLE || signal==ALERT; }
    private static VoxelShape[] shapes(BlockState s) {return SHAPES[s.get(FACING).getHorizontal()+(s.get(REAR)?4:0)];}

    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        var world=ctx.getWorld();
        var dir=ctx.getHorizontalPlayerFacing();
        var rear=ctx.getBlockPos().offset(dir);
        var state=getDefaultState().with(FACING,dir.getOpposite());
        if(!world.isChunkLoaded(rear) || !world.getWorldBorder().contains(rear) || !world.getBlockState(rear).isAir()
                || ctx.getPlayer()!=null && !world.canPlayerModifyAt(ctx.getPlayer(),rear)
                || !world.canPlace(state.with(REAR,true),rear,ShapeContext.absent())) return null;
        return state;
    }
    @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack) {
        if(w.isClient || s.get(REAR))return;
        var rear=p.offset(s.get(FACING).getOpposite());
        if (!w.getBlockState(rear).isAir() || !w.setBlockState(rear,s.with(REAR,true),NOTIFY_ALL))
            w.breakBlock(p,placer==null || !(placer instanceof PlayerEntity player) || !player.isCreative());
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction dir,BlockState next,
                    WorldAccess w,BlockPos p,BlockPos near) {
        if(dir==(s.get(REAR)?s.get(FACING):s.get(FACING).getOpposite()) && !pair(s,next))
            return Blocks.AIR.getDefaultState();
        return s;
    }
    @Override public void onBreak(World w,BlockPos p,BlockState s,PlayerEntity player) {
        if(!w.isClient && player.isCreative() && s.get(REAR)) {
            var front=controller(s,p);
            if(pair(s,w.getBlockState(front)))w.setBlockState(front,Blocks.AIR.getDefaultState(),NOTIFY_ALL|SKIP_DROPS);
        }
        super.onBreak(w,p,s,player);
    }
    @Override public BlockEntity createBlockEntity(BlockPos pos,BlockState state) {
        return state.get(REAR)||WideAirportGate.second(state)?null:new AirportGateEntity(pos,state);
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx) {
        return shapes(s)[raised(s.get(REAR),s.get(SIGNAL))?0:1];
    }
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx) {
        boolean back=s.get(REAR);
        int signal=s.get(SIGNAL);
        boolean pass=raised(back,signal);
        if(back && pass) {
            pass=ctx instanceof EntityShapeContext c && c.getEntity() instanceof PlayerEntity player
                    && w.getBlockEntity(controller(s,p)) instanceof AirportGateEntity gate && gate.permits(player);
        }
        return shapes(s)[pass?2:3];
    }
    @Override public void onEntityCollision(BlockState s,World w,BlockPos p,Entity entity) {
        if(w instanceof ServerWorld level && entity instanceof ServerPlayerEntity player && player.isAlive()
                && !player.isSpectator() && level.getBlockEntity(controller(s,p)) instanceof AirportGateEntity gate)
            gate.enter(level,player);
    }
    @Override public void scheduledTick(BlockState s,ServerWorld w,BlockPos p,Random random) {
        if(!s.get(REAR) && !WideAirportGate.second(s) && w.getBlockEntity(p) instanceof AirportGateEntity gate)gate.advance(w);
    }
    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit) {
        if(!player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get()))return ActionResult.PASS;
        if(player instanceof ServerPlayerEntity serverPlayer)AirportNet.open(serverPlayer,controller(s,p));
        return ActionResult.success(w.isClient);
    }
}
