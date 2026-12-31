package dev.js.mtrheadlight.xiamen;

import net.minecraft.block.*;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/** Four 4/16 treads with a half-pixel nosing, matching the MSD decorative stair module. */
public final class StationStair extends StairsBlock {
    public static Direction ascent(BlockState base) {
        if (!base.contains(FACING)) return null;
        if ((base.getBlock() instanceof StairsBlock
                && base.get(net.minecraft.state.property.Properties.BLOCK_HALF)==net.minecraft.block.enums.BlockHalf.BOTTOM)
                || MSD.equals(Registries.BLOCK.getId(base.getBlock()))) return base.get(FACING);
        return null;
    }
    private static final Identifier MSD=new Identifier("msd","decoration_stair");

    // On a narrow stair, looking along the flight leaves the mounting edge to the click.
    public static Direction edge(ItemPlacementContext ctx, Direction up, Direction preferred) {
        if (up==null || preferred.getAxis()!=up.getAxis()) return preferred;
        var hit=ctx.getHitPos(); var p=ctx.getBlockPos();
        return up.getAxis()==Direction.Axis.Z ? (hit.x-p.getX()<.5?Direction.WEST:Direction.EAST)
                : (hit.z-p.getZ()<.5?Direction.NORTH:Direction.SOUTH);
    }

    // The top landing is level with the last stair. The foot is one block lower.
    public static final int FLAT=0, START=1, MIDDLE=2, END=3;
    public record Flight(int segment, Direction up, boolean mounted) {}
    public static Flight flight(ItemPlacementContext ctx,int fixed) {
        var world=ctx.getWorld();var p=ctx.getBlockPos();
        Direction up=ascent(world.getBlockState(p.down()));
        if(fixed==FLAT)return new Flight(FLAT,null,false);
        if(up!=null && (fixed<0 || fixed==MIDDLE))return new Flight(MIDDLE,up,true);
        if(fixed<0 || fixed==START)for(Direction side:Direction.Type.HORIZONTAL)
            if(ascent(world.getBlockState(p.offset(side)))==side)return new Flight(START,side,false);
        if(fixed<0 || fixed==END) {
            for(Direction side:Direction.Type.HORIZONTAL) {
                if(ascent(world.getBlockState(p.down().offset(side)))==side.getOpposite())
                    return new Flight(END,side.getOpposite(),false);
            }
        }
        return new Flight(fixed<0?FLAT:fixed,null,false);
    }
    // A and B are the two open ends in clockwise order. The side of each neighbour
    // tells us whether the rails meet on the near or the far corner of this cell.
    public record Bend(Direction a,Direction b,boolean inner) {}
    public static Bend bend(ItemPlacementContext ctx,java.util.function.Predicate<BlockState> accepts,boolean centre){
        var p=ctx.getBlockPos();var w=ctx.getWorld();
        boolean low=dev.js.mtrheadlight.decor.RailHeight.bottom(w.getBlockState(p.down()));
        for(Direction a:Direction.Type.HORIZONTAL){
            var b=a.rotateYClockwise();var first=w.getBlockState(p.offset(a));var second=w.getBlockState(p.offset(b));
            if(!accepts.test(first)||!accepts.test(second) || dev.js.mtrheadlight.decor.RailHeight.low(first)!=low
                    || dev.js.mtrheadlight.decor.RailHeight.low(second)!=low)continue;
            var u=first.get(FACING);var v=second.get(FACING);
            if(centre){if(u.getAxis()==a.getAxis() && v.getAxis()==b.getAxis())return new Bend(a,b,false);}
            else if(u==b && v==a)return new Bend(a,b,true);
            else if(u==b.getOpposite() && v==a.getOpposite())return new Bend(a,b,false);
        }
        return null;
    }
    // The twin tubes follow the full pitch. The sheet guard adds its nosing clearance separately.
    static int height(int segment,int along) {
        return segment==MIDDLE ? along : 0;
    }

    private static final class TreadContext extends ItemPlacementContext {
        TreadContext(ItemPlacementContext ctx,BlockPos top) {
            super(ctx.getWorld(),ctx.getPlayer(),ctx.getHand(),ctx.getStack(),new net.minecraft.util.hit.BlockHitResult(
                    new net.minecraft.util.math.Vec3d(ctx.getHitPos().x,top.getY(),ctx.getHitPos().z),Direction.UP,top,false));
        }
    }
    // Forward the original stack to the chosen fixed BlockItem for vanilla placement and consumption.
    public static final class Selector extends Item {
        private final java.util.function.Function<ItemPlacementContext,BlockState> select;
        public Selector(java.util.function.Function<ItemPlacementContext,BlockState> select) {
            super(new Item.Settings()); this.select=select;
        }
        @Override public net.minecraft.util.ActionResult useOnBlock(ItemUsageContext use){
            var ctx=redirect(new ItemPlacementContext(use));
            if(ctx==null || !ctx.canPlace())return net.minecraft.util.ActionResult.FAIL;
            var state=RailJoin.prepare(ctx,select.apply(ctx));
            if(state==null || !(state.getBlock().asItem() instanceof BlockItem item))return net.minecraft.util.ActionResult.FAIL;
            var target=new SelectedContext(ctx,state);
            if(!target.getBlockPos().equals(ctx.getBlockPos()))return net.minecraft.util.ActionResult.FAIL;
            var result=item.place(target);
            if(result.isAccepted() && !ctx.getWorld().isClient)RailJoin.connect(ctx);
            return result;
        }
    }
    private static final class SelectedContext extends ItemPlacementContext {
        final BlockState selected;
        SelectedContext(ItemPlacementContext ctx,BlockState state){
            super(ctx.getWorld(),ctx.getPlayer(),ctx.getHand(),ctx.getStack(),new net.minecraft.util.hit.BlockHitResult(
                    ctx.getHitPos(),Direction.UP,ctx.getBlockPos(),false));
            selected=state;
        }
        @Override public net.minecraft.util.math.Direction getHorizontalPlayerFacing(){return selected==null?super.getHorizontalPlayerFacing():selected.get(FACING);}
    }
    public static final class RailItem extends BlockItem {
        public RailItem(Block block) { super(block,new Item.Settings()); }
        @Override public ItemPlacementContext getPlacementContext(ItemPlacementContext ctx) {return redirect(ctx);}
        @Override protected BlockState getPlacementState(ItemPlacementContext ctx){
            if(ctx instanceof SelectedContext choice)return canPlace(ctx,choice.selected)?choice.selected:null;
            return super.getPlacementState(ctx);
        }
    }
    static ItemPlacementContext redirect(ItemPlacementContext ctx) {
            if (ctx.getSide().getAxis().isHorizontal() && !ctx.canReplaceExisting()) {
                var stair=ctx.getBlockPos().offset(ctx.getSide().getOpposite());
                var up=ascent(ctx.getWorld().getBlockState(stair));
                if (up!=null) {
                    if(ctx.getSide()==up.getOpposite() && ctx.canPlace()) {
                        var below=ctx.getBlockPos().down();
                        var support=ctx.getWorld().getBlockState(below);
                        if(ascent(support)==null && support.isSideSolidFullSquare(ctx.getWorld(),below,Direction.UP))return ctx;
                    }
                    var top=stair.up();
                    var shifted=new TreadContext(ctx,top);
                    if (!shifted.getBlockPos().equals(top) || !shifted.canPlace() ||
                            (ctx.getPlayer()!=null && !ctx.getWorld().canPlayerModifyAt(ctx.getPlayer(),top))) return null;
                    return shifted;
                }
            }
        return ctx;
    }
    private static final VoxelShape[][][] PROFILES=new VoxelShape[5][2][4];
    static {
        for(var type:net.minecraft.block.enums.StairShape.values())for(int h=0;h<2;h++)for(var f:Direction.Type.HORIZONTAL){
            var shape=VoxelShapes.empty();
            int turns=(f.getHorizontal()+2)%4;
            boolean left=type.name().endsWith("LEFT"),inner=type.name().startsWith("INNER");
            for(int i=0;i<4;i++){
                int y=h==0?4*i:12-4*i,run=16-4*i;
                int lo=left?0:16-run,hi=left?run:16;
                boolean outer=type.name().startsWith("OUTER");
                shape=VoxelShapes.union(shape,BrtFitting.box(turns,outer?lo:0,y,0,outer?hi:16,y+4,run));
                if(inner && i!=0)shape=VoxelShapes.union(shape,BrtFitting.box(turns,lo,y,run,hi,y+4,16));
            }
            PROFILES[type.ordinal()][h][f.getHorizontal()]=shape.simplify();
        }
    }
    private StationStair() {
        super(Blocks.SMOOTH_STONE.getDefaultState(),Settings.create().strength(2).sounds(BlockSoundGroup.STONE).nonOpaque());
    }
    static Item register(String key) {
        var id=new Identifier("mtrlte",key);
        var block=Registry.register(Registries.BLOCK,id,new StationStair());
        return Registry.register(Registries.ITEM,id,new BlockItem(block,new Item.Settings()));
    }
    @Override public VoxelShape getOutlineShape(BlockState s,BlockView world,BlockPos pos,ShapeContext ctx){
        return PROFILES[s.get(SHAPE).ordinal()][s.get(HALF)==net.minecraft.block.enums.BlockHalf.TOP?1:0][s.get(FACING).getHorizontal()];
    }
}
