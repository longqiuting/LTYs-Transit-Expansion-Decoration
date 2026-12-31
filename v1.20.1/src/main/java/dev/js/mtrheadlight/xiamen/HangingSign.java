package dev.js.mtrheadlight.xiamen;

import java.util.*;
import mtr.block.BlockRailwaySign;
import mtr.block.IBlock;
import mtr.mappings.BlockEntityMapper;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.*;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.registry.*;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.util.*;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.util.shape.*;
import net.minecraft.world.*;

/** Tianjin single-row lengths. Two MTR sign endpoints share one continuous Xiamen housing. */
final class HangingSign extends BlockRailwaySign {
    private static final IntProperty INDEX=IntProperty.of("index",0,7);
    static BlockEntityType<Face> type;
    final int span;
    final boolean passage;
    HangingSign(int n,boolean odd,boolean passage){
        super(n,odd);
        this.passage=passage;
        span=(n*8+2*getXStart())/16;
        setDefaultState(getDefaultState().with(INDEX,0));
    }
    static void register(){
        var blocks=new ArrayList<Block>();var items=new ArrayList<Item>();
        for(boolean passage:new boolean[]{false,true})for(int n=2;n<=13;n++)for(boolean odd:new boolean[]{false,true}){
            if(n==2 && odd)continue;
            var id=new Identifier("mtrlte",(passage?"xiamen_pid_":"xiamen_hanging_")+n+(odd?"_odd":"_even"));
            var sign=Registry.register(Registries.BLOCK,id,new HangingSign(n,odd,passage));
            blocks.add(sign);items.add(Registry.register(Registries.ITEM,id,new BlockItem(sign,new Item.Settings())));
        }
        var pole=new Identifier("mtrlte","xiamen_pid_rod");
        items.add(Registry.register(Registries.ITEM,pole,new BlockItem(Registry.register(Registries.BLOCK,pole,new Rod()),new Item.Settings())));
        type=Registry.register(Registries.BLOCK_ENTITY_TYPE,new Identifier("mtrlte","xiamen_hanging"),
                FabricBlockEntityTypeBuilder.create(Face::new,blocks.toArray(Block[]::new)).build());
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP,XiamenObjects.CORE_TAB_ID))
                .register(entries->{for(var item:items)entries.add(item);});
    }
    @Override public String getTranslationKey(){return (passage?"block.mtrlte.xiamen_pid_":"block.mtrlte.xiamen_hanging_")+length+(isOdd?"_odd":"_even");}
    @Override public int getXStart(){return Math.floorMod((isOdd?8:0)-length*4,16);}
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){super.appendProperties(b);b.add(INDEX);}
    private BlockState cell(Direction f,int i){return getDefaultState().with(INDEX,i).with(FACING,i==span-1?f.getOpposite():f);}
    private Direction front(BlockState s){return s.get(INDEX)==span-1?s.get(FACING).getOpposite():s.get(FACING);}
    @Override public BlockState getPlacementState(ItemPlacementContext c){
        var w=c.getWorld();var f=c.getHorizontalPlayerFacing();
        for(int i=1;i<span;i++){
            var q=c.getBlockPos().offset(f.rotateYClockwise(),i);
            if(!w.isChunkLoaded(q)||!w.getWorldBorder().contains(q)||!w.getBlockState(q).isAir()
                    || c.getPlayer()!=null && !w.canPlayerModifyAt(c.getPlayer(),q) || !w.canPlace(cell(f,i),q,ShapeContext.absent()))return null;
        }
        return cell(f,0);
    }
    @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){
        if(w.isClient || s.get(INDEX)!=0)return;
        var f=s.get(FACING);
        for(int i=1;i<span;i++){
            var q=p.offset(f.rotateYClockwise(),i);
            if(!w.getBlockState(q).isAir() || !w.setBlockState(q,cell(f,i),NOTIFY_ALL)){
                w.breakBlock(p,!(placer instanceof PlayerEntity pe && pe.isCreative()));return;
            }
        }
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction d,BlockState next,WorldAccess w,BlockPos p,BlockPos q){
        var f=front(s);int step=d==f.rotateYClockwise()?1:d==f.rotateYCounterclockwise()?-1:0;
        int i=s.get(INDEX)+step;
        if(step!=0 && i>=0 && i<span && (!next.isOf(this)||next.get(INDEX)!=i||front(next)!=f))return Blocks.AIR.getDefaultState();
        return s;
    }
    @Override public void onBreak(World w,BlockPos p,BlockState s,PlayerEntity player){
        if(!w.isClient && player.isCreative() && s.get(INDEX)>0){
            var origin=p.offset(front(s).rotateYCounterclockwise(),s.get(INDEX));
            if(w.getBlockState(origin)==cell(front(s),0))w.setBlockState(origin,Blocks.AIR.getDefaultState(),NOTIFY_ALL|SKIP_DROPS);
        }
        // The base class searches through unrelated adjacent MTR signs for an endpoint.
        w.syncWorldEvent(player,2001,p,Block.getRawIdFromState(s));
    }
    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit){
        if(!player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get()) || !player.canModifyBlocks())return ActionResult.PASS;
        var f=front(s);int end=hit.getSide()==f?span-1:0;
        var q=p.offset(f.rotateYClockwise(),end-s.get(INDEX));
        if(player instanceof ServerPlayerEntity server && w.isChunkLoaded(q) && w.canPlayerModifyAt(player,q) && w.getBlockEntity(q) instanceof Face)
            mtr.packet.PacketTrainDataGuiServer.openRailwaySignScreenS2C(server,q);
        return ActionResult.success(w.isClient);
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx){
        int i=s.get(INDEX);boolean end=i==0 || i==span-1;int x=end?getXStart():0;var f=s.get(FACING);
        if(passage)return IBlock.getVoxelShapeByDirection(0,7.1,6.96,16,16,9.04,f);
        var panel=IBlock.getVoxelShapeByDirection(x,0,6.96,16,9,9.04,f);
        return end?VoxelShapes.union(panel,IBlock.getVoxelShapeByDirection(x+1,9,7,x+3,16,9,f)):panel;
    }
    @Override public BlockRenderType getRenderType(BlockState s){return BlockRenderType.MODEL;}
    @Override public BlockEntityMapper createBlockEntity(BlockPos pos,BlockState state){
        int i=state.get(INDEX);return i==0 || i==span-1?new Face(pos,state):null;
    }
    static final class Rod extends HorizontalFacingBlock {
        static final IntProperty SLOT=IntProperty.of("slot",0,3);
        Rod(){super(Settings.create().strength(1.2f).nonOpaque());}
        @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){b.add(FACING,SLOT);}
        @Override public BlockState getPlacementState(ItemPlacementContext c){
            var w=c.getWorld();var p=c.getBlockPos();
            for(var near:new BlockPos[]{p.down(),p.up()}){
                var s=w.getBlockState(near);if(s.isOf(this))return s;
                if(s.getBlock() instanceof HangingSign sign && !sign.passage && (s.get(INDEX)==0 || s.get(INDEX)==sign.span-1))
                    return getDefaultState().with(FACING,s.get(FACING)).with(SLOT,sign.getXStart()/4);
            }
            return getDefaultState().with(FACING,c.getHorizontalPlayerFacing()).with(SLOT,0);
        }
        @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx){
            int x=s.get(SLOT)*4;return IBlock.getVoxelShapeByDirection(x+.8,0,6.8,x+3.2,16,9.2,s.get(FACING));
        }
    }
    static final class Face extends TileEntityRailwaySign {
        Face(BlockPos p,BlockState state){super(((HangingSign)state.getBlock()).length,((HangingSign)state.getBlock()).isOdd,p,state);}
        // MTR maps only its own 2–7 slot blocks. Every length here belongs to LTED's registered type.
        @Override public BlockEntityType<?> getType(){return HangingSign.type;}
    }
}
