package dev.js.mtrheadlight.xiamen.fangsu;

import dev.js.mtrheadlight.xiamen.BrtFitting;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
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
import net.minecraft.world.WorldAccess;

/** The MTR controller still owns exactly two halves. Reserve the remaining cells without another ticker. */
public final class BrtUpper extends Block {
    private static final IntProperty LEVEL=IntProperty.of("level",1,2);
    private static BrtUpper block;
    private BrtUpper(){ super(Settings.create().dynamicBounds().nonOpaque().strength(2).dropsNothing()); }
    static void register(){block=Registry.register(Registries.BLOCK,new Identifier("mtrlte","brt_upper"),new BrtUpper());}
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> builder){builder.add(LEVEL);}
    public static boolean high(Block b){
        return b instanceof FangsuPsdGlassBlock || b instanceof FangsuPsdDoorBlock d && d.def().id().contains("_high_")
                || b instanceof FangsuPsdEndDoorBlock end && end.def().id().contains("brtduanmen");
    }
    public static boolean base(BlockState state){
        return high(state.getBlock()) && (state.getBlock() instanceof FangsuPsdGlassBlock
                || state.contains(Properties.DOUBLE_BLOCK_HALF) && state.get(Properties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.LOWER);
    }
    public static boolean extendedBase(BlockState s){ return base(s) && !(s.getBlock() instanceof FangsuPsdEndDoorBlock); }
    public static int level(BlockState s){return s.get(LEVEL);}
    private static final VoxelShape HALF=Block.createCuboidShape(0,0,0,16,8,16);
    static VoxelShape half(VoxelShape shape){
        return shape.isEmpty()?shape:VoxelShapes.combineAndSimplify(shape,HALF,net.minecraft.util.function.BooleanBiFunction.AND);
    }
    static boolean fits(ItemPlacementContext ctx,int first){
        for(int n=first;n<=2;n++){
            BlockPos p=ctx.getBlockPos().up(n);
            if(!dev.js.mtrheadlight.xiamen.BrtFitting.room(ctx,p))return false;
        }
        return true;
    }
    public static void complete(World world,BlockPos base,int first){
        if(world.isClient || !base(world.getBlockState(base)))return;
        for(int n=first;n<=2;n++){
            BlockPos p=base.up(n);
            if(world.getBlockState(p).isAir())world.setBlockState(p,block.getDefaultState().with(LEVEL,n),NOTIFY_ALL);
        }
    }
    private static boolean valid(BlockState state,BlockView world,BlockPos pos){
        int level=state.get(LEVEL);
        BlockState root=world.getBlockState(pos.down(level));
        if(!base(root))return false;
        if(root.getBlock() instanceof FangsuPsdGlassBlock)return level==1||world.getBlockState(pos.down()).isOf(block);
        return level==2 && world.getBlockState(pos.down()).isOf(root.getBlock());
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction d,BlockState other,WorldAccess world,BlockPos p,BlockPos near){
        return d==Direction.DOWN&&!valid(s,world,p)?Blocks.AIR.getDefaultState():s;
    }
    // Lighting may run while this chunk is still being built. The partial,
    // non-waterlogged panel always passes skylight, regardless of its neighbours.
    @Override public boolean isTransparent(BlockState state, BlockView world, BlockPos pos) { return true; }
    @Override public VoxelShape getCullingShape(BlockState state, BlockView world, BlockPos pos) { return VoxelShapes.empty(); }

    @Override public VoxelShape getOutlineShape(BlockState s,BlockView world,BlockPos p,ShapeContext ctx){
        return section(s,world,p,ctx,false);
    }
    @Override public VoxelShape getCollisionShape(BlockState s,BlockView world,BlockPos p,ShapeContext ctx){
        return section(s,world,p,ctx,true);
    }
    private VoxelShape section(BlockState s,BlockView world,BlockPos p,ShapeContext ctx,boolean collision){
        if(!valid(s,world,p))return VoxelShapes.empty();
        BlockPos base=p.down(s.get(LEVEL));
        var root=world.getBlockState(base);
        var leaf=collision?root.getCollisionShape(world,base,ctx):root.getOutlineShape(world,base,ctx);
        return s.get(LEVEL)==2 && extendedBase(root)?BrtFitting.withCover(half(leaf),world,p):leaf;
    }
    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit){
        if(!valid(s,w,p))return ActionResult.PASS;
        var base=p.down(s.get(LEVEL));
        if(s.get(LEVEL)==2 && extendedBase(w.getBlockState(base)) && BrtFitting.hitsCover(w,p,hit))
            return w.getBlockState(p.up()).onUse(w,player,hand,hit.withBlockPos(p.up()));
        return w.getBlockState(base).onUse(w,player,hand,hit.withBlockPos(base));
    }
    @Override public ItemStack getPickStack(BlockView w,BlockPos p,BlockState s){
        if(!valid(s,w,p))return ItemStack.EMPTY;
        var base=p.down(s.get(LEVEL));return w.getBlockState(base).getBlock().getPickStack(w,base,w.getBlockState(base));
    }
    @Override public void onBreak(World w,BlockPos p,BlockState s,PlayerEntity player){
        if(!w.isClient && valid(s,w,p)){
            var base=p.down(s.get(LEVEL));var root=w.getBlockState(base);
            if(root.getBlock() instanceof FangsuPsdDoorBlock door)base=door.anchor(root,base);
            w.breakBlock(base,!player.isCreative(),player);
        }
        super.onBreak(w,p,s,player);
    }
}
