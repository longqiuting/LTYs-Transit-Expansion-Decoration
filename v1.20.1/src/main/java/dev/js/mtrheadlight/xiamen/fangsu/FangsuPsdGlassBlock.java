// 方速厦门屏蔽门的玻璃板 —— 一个方块 = 完整一格（格内左右两个半片），几何全部由 BER 画。
package dev.js.mtrheadlight.xiamen.fangsu;

import dev.js.mtrheadlight.xiamen.BrtFitting;

import mtr.mappings.BlockEntityMapper;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.MapColor;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.Items;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/** Fixed BRT panels. A joint belongs to the two neighbouring columns, independently on either edge. */
public class FangsuPsdGlassBlock extends HorizontalFacingBlock implements BlockEntityProvider {
    private static final BooleanProperty LEFT = BooleanProperty.of("joined_left");
    private static final BooleanProperty RIGHT = BooleanProperty.of("joined_right");
    private final VoxelShape[][] shapes=new VoxelShape[4][4];
    private Item item;

    public FangsuPsdGlassBlock(FangsuPsdGlassDef def) {
        super(AbstractBlock.Settings.create().dynamicBounds().mapColor(MapColor.CLEAR)
                .strength(1.0F).sounds(BlockSoundGroup.GLASS).nonOpaque());
        setDefaultState(getDefaultState().with(FACING,Direction.NORTH).with(LEFT,false).with(RIGHT,false));
        for(Direction f:Direction.Type.HORIZONTAL)for(int mask=0;mask<4;mask++) {
            VoxelShape panel=mtr.block.IBlock.getVoxelShapeByDirection(0,0,3,16,16,4,f);
            for(int edge=0;edge<2;edge++)if((mask & (1<<edge))==0){
                double x=edge==0?0:15.6;
                panel=VoxelShapes.union(panel,mtr.block.IBlock.getVoxelShapeByDirection(x,0,2.001,x+.4,16,3,f));
            }
            shapes[f.getHorizontal()][mask]=panel;
        }
    }
    public void setItem(Item value){item=value;}
    @Override public Item asItem(){return item==null?Items.AIR:item;}

    public static boolean joined(BlockState state,boolean left){return state.get(left?LEFT:RIGHT);}
    private VoxelShape shapeFor(BlockState s){
        return shapes[s.get(FACING).getHorizontal()][(s.get(LEFT)?1:0)|(s.get(RIGHT)?2:0)];
    }
    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockView world, final BlockPos pos,
                                        final ShapeContext context) {
        return column(state,world,pos);
    }

    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world, final BlockPos pos,
                                      final ShapeContext context) {
        return column(state,world,pos);
    }

    /**
     * 不让邻居朝我们的面被剔除。
     *
     * <p>默认 {@code getCullingShape} 是整格立方体，玻璃只有 1 px 厚，邻居的贴面会被判成「看不见」
     * 而不画，墙上就出现一个方块大小的洞（{@code dep_on_wall} / eyecandy 都踩过这个坑）。
     */
    @Override
    public VoxelShape getCullingShape(final BlockState state, final BlockView world, final BlockPos pos) {
        return VoxelShapes.empty();
    }

    // Lighting may run while this chunk is still being built. The partial,
    // non-waterlogged panel always passes skylight, regardless of its neighbours.
    @Override public boolean isTransparent(BlockState state, BlockView world, BlockPos pos) { return true; }

    private VoxelShape column(BlockState state,BlockView w,BlockPos p){
        VoxelShape part=shapeFor(state);
        if(w.getBlockState(p.up()).getBlock() instanceof BrtUpper)return part;
        // A glass panel from an older save has no upper cells until a fascia is installed.
        return VoxelShapes.union(part,part.offset(0,1,0),BrtUpper.half(part).offset(0,2,0));
    }

    private static boolean compatible(BlockState a,BlockState b){
        return b.isOf(a.getBlock()) && b.get(FACING)==a.get(FACING);
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction dir,BlockState other,
            WorldAccess world,BlockPos pos,BlockPos near){
        Direction right=s.get(FACING).rotateYClockwise();
        if(dir.getAxis()==right.getAxis() && !compatible(s,other))return s.with(dir==right?RIGHT:LEFT,false);
        return s;
    }
    @Override public void onPlaced(World w,BlockPos p,BlockState s,net.minecraft.entity.LivingEntity placer,net.minecraft.item.ItemStack stack){
        super.onPlaced(w,p,s,placer,stack);
        BrtUpper.complete(w,p,1);
        BrtFitting.attach(w,p,s.get(FACING));
    }
    @Override public BlockState getPlacementState(ItemPlacementContext ctx){
        if(!BrtUpper.fits(ctx,1) || !BrtFitting.room(ctx,ctx.getBlockPos().up(3)))return null;
        return getDefaultState().with(FACING,FangsuPsdPlacement.facingOf(ctx));
    }
    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b){b.add(FACING,LEFT,RIGHT);}

    @Override public ActionResult onUse(BlockState s,World w,BlockPos p,PlayerEntity player,Hand hand,BlockHitResult hit){
        if(!FangsuPsdInteract.isBrush(player.getStackInHand(hand)))return ActionResult.PASS;
        if(w.isClient)return ActionResult.SUCCESS;
        if(!player.canModifyBlocks() || !w.canPlayerModifyAt(player,p))return ActionResult.FAIL;
        Direction right=s.get(FACING).rotateYClockwise();
        boolean left=(hit.getPos().x-p.getX()-.5)*right.getOffsetX()+(hit.getPos().z-p.getZ()-.5)*right.getOffsetZ()<0;
        BlockPos q=p.offset(right,left?-1:1);
        if(!w.isChunkLoaded(q))return ActionResult.FAIL;
        if(!compatible(s,w.getBlockState(q))){left=!left;q=p.offset(right,left?-1:1);}
        if(!w.isChunkLoaded(q)||!w.canPlayerModifyAt(player,q))return ActionResult.FAIL;
        BlockState other=w.getBlockState(q);
        if(!compatible(s,other))return ActionResult.CONSUME;
        boolean link=!player.isSneaking();
        if(joined(s,left)==link && joined(other,!left)==link)return ActionResult.CONSUME;
        w.setBlockState(p,s.with(left?LEFT:RIGHT,link),NOTIFY_LISTENERS);
        w.setBlockState(q,other.with(left?RIGHT:LEFT,link),NOTIFY_LISTENERS);
        return ActionResult.CONSUME;
    }

    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new FangsuPsdGlassEntity(pos, state);
    }

    /**
     * 玻璃板的方块实体：<b>没有 NBT、没有状态</b>，唯一的作用是给
     * {@link FangsuPsdGlassRenderer} 一个可以挂 BER 的位置（几何在 {@code door.obj} 里，
     * 原版方块模型表达不了）。
     *
     * <p>{@code state} 允许为 {@code null}：{@code BlockItem} 在物品栏 / 手持渲染时会传 null，
     * 兜底成空气（PIDS 那边踩过一次 NPE）。
     */
    public static class FangsuPsdGlassEntity extends BlockEntityMapper {

        public FangsuPsdGlassEntity(final BlockPos pos, final BlockState state) {
            super(FangsuPsdBlocks.glassEntityType(), pos,
                    state == null ? Blocks.AIR.getDefaultState() : state);
        }

        @Override
        public void writeCompoundTag(final net.minecraft.nbt.NbtCompound nbt) {
        }
    }
}
