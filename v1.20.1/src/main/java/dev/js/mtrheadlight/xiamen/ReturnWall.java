package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.block.WaterResistantBlock;
import dev.js.mtrheadlight.xiamen.fangsu.BrtUpper;
import mtr.block.IBlock;
import net.minecraft.block.*;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.*;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.*;

/** A wall is not a PSD neighbour. It must not close off the end gate's AIR side. */
class ReturnWall extends Block implements BlockEntityProvider, WaterResistantBlock {
    private static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;
    static final BooleanProperty RAISED = BooleanProperty.of("raised");
    static final IntProperty PART = IntProperty.of("part",0,2);
    private static final java.util.EnumMap<XiamenLine,ReturnWall> HIGH_WALLS = new java.util.EnumMap<>(XiamenLine.class);
    private static final java.util.EnumMap<XiamenLine,ReturnWall> LOW_WALLS = new java.util.EnumMap<>(XiamenLine.class);
    final XiamenLine line;
    final boolean low;

    ReturnWall(XiamenLine line, boolean low) {
        this(line,low,Settings.create());
    }

    ReturnWall(XiamenLine line,boolean low,Settings settings) {
        super(settings.nonOpaque().strength(2).sounds(net.minecraft.sound.BlockSoundGroup.GLASS));
        this.line=line;
        this.low=low;
        setDefaultState(getDefaultState().with(PART,0).with(RAISED,false));
    }

    static ReturnWall of(XiamenLine line,boolean low) {
        return (low ? LOW_WALLS : HIGH_WALLS).get(line);
    }
    static void forEach(java.util.function.Consumer<ReturnWall> consumer) {
        HIGH_WALLS.values().forEach(consumer);
        LOW_WALLS.values().forEach(consumer);
    }

    static void register() {
        for (var line : XiamenLine.values()) {
            HIGH_WALLS.put(line,register(line,false));
            if (XiamenObjects.set(line).apgEnd!=null) LOW_WALLS.put(line,register(line,true));
        }
    }

    private static ReturnWall register(XiamenLine line,boolean low) {
        var id = new Identifier("mtrlte",line.id(low ? "apg_end_wall_" : "psd_end_wall_"));
        var block = Registry.register(Registries.BLOCK,id,new ReturnWall(line,low));
        registerItem(id,block);
        return block;
    }

    static void registerItem(Identifier id, ReturnWall block) {
        Registry.register(Registries.ITEM,id,new BlockItem(block,new Item.Settings()) {
            @Override public ItemPlacementContext getPlacementContext(ItemPlacementContext ctx) {
                // Clicking the narrow end of a rail, upper glass or fascia starts at floor height.
                if (ctx.getSide().getAxis().isVertical()) return ctx;
                var pos = ctx.getBlockPos();
                var clicked = ctx.getWorld().getBlockState(pos.offset(ctx.getSide().getOpposite()));
                int dy = block instanceof BrtEnd && BrtFitting.isFascia(clicked) ? 3
                        : block instanceof BrtEnd && clicked.getBlock() instanceof BrtUpper ? BrtUpper.level(clicked)
                        : block instanceof BrtEnd && BrtUpper.high(clicked.getBlock()) && clicked.contains(IBlock.HALF) && clicked.get(IBlock.HALF)==DoubleBlockHalf.UPPER ? 1
                        : clicked.getBlock() instanceof ReturnWall ? clicked.get(PART)
                        : clicked.getBlock() instanceof XiamenPsdBlocks.Top
                        && (block instanceof EscapeDoor || clicked.get(mtr.block.BlockPSDTop.AIR_LEFT) || clicked.get(mtr.block.BlockPSDTop.AIR_RIGHT)) ? 2
                        : (isEnd(clicked) || block instanceof EscapeDoor && (clicked.getBlock() instanceof XiamenPsdBlocks.Glass
                        || clicked.getBlock() instanceof XiamenPsdBlocks.Door
                        || clicked.getBlock() instanceof XiamenPsdBlocks.ApgGlass || clicked.getBlock() instanceof XiamenPsdBlocks.ApgDoor)) && clicked.get(IBlock.HALF)==DoubleBlockHalf.UPPER ? 1 : 0;
                if (dy==0) return ctx;
                var base = pos.down(dy);
                var adjusted = ItemPlacementContext.offset(ctx,base,ctx.getSide());
                return adjusted.getBlockPos().equals(base) && adjusted.canPlace() ? adjusted : null;
            }
        });
    }

    @Override protected void appendProperties(StateManager.Builder<Block,BlockState> b) {
        b.add(FACING,PART,RAISED);
    }
    @Override public CornerGlass createBlockEntity(BlockPos p,BlockState s) { return new CornerGlass(p,s); }

    private static boolean isEnd(BlockState s) {
        return s.getBlock() instanceof XiamenPsdBlocks.GlassEnd || s.getBlock() instanceof XiamenPsdBlocks.ApgEnd;
    }

    BlockState aligned(ItemPlacementContext c) {
        BlockPos p=c.getBlockPos();
        for (Direction d : Direction.Type.HORIZONTAL) {
            var s=c.getWorld().getBlockState(p.offset(d));
            if (!isEnd(s) || s.get(IBlock.HALF)!=DoubleBlockHalf.LOWER || s.get(FACING)!=d) continue;
            if (line!=XiamenObjects.lineOf(s.getBlock()) || low!=(s.getBlock() instanceof XiamenPsdBlocks.ApgEnd)) continue;
            boolean l=CornerGlass.left(s), r=CornerGlass.right(s);
            if (!l && !r) continue;
            Direction right=d.rotateYClockwise();
            double t=(c.getHitPos().x-p.getX()-.5)*right.getOffsetX()
                    +(c.getHitPos().z-p.getZ()-.5)*right.getOffsetZ();
            Direction edge=l && (!r || t<0) ? right.getOpposite() : right;
            var header=c.getWorld().getBlockState(p.offset(d).up(2));
            boolean raised=!low && header.getBlock() instanceof XiamenPsdBlocks.Top
                    && header.get(mtr.block.BlockPSDTop.PERSISTENT)!=mtr.block.BlockPSDTop.EnumPersistent.NONE;
            return getDefaultState().with(FACING,edge).with(RAISED,raised);
        }
        for (Direction d : Direction.Type.HORIZONTAL) {
            var s=c.getWorld().getBlockState(p.offset(d));
            if (s.getBlock() instanceof ReturnWall wall && !(s.getBlock() instanceof EscapeDoor) && s.get(PART)==0 && s.get(FACING).getAxis()!=d.getAxis()
                    && !(wall instanceof BrtEnd) && wall.line==line && wall.low==low) {
                return getDefaultState().with(FACING,s.get(FACING)).with(RAISED,!low && s.get(RAISED));
            }
        }
        return getDefaultState().with(FACING,c.getHorizontalPlayerFacing());
    }

    @Override public BlockState getPlacementState(ItemPlacementContext ctx) {
        var state=aligned(ctx);
        var world=ctx.getWorld();
        for(int i=1;i<=(low?1:2);i++) {
            var p=ctx.getBlockPos().up(i);
            if (world.isOutOfHeightLimit(p) || !world.getBlockState(p).isAir()
                    || !world.canPlace(state.with(PART,i),p,ShapeContext.absent())) return null;
        }
        return state;
    }

    @Override public void onPlaced(World w,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack) {
        w.setBlockState(p.up(),s.with(PART,1),NOTIFY_ALL);
        if (!low) w.setBlockState(p.up(2),s.with(PART,2),NOTIFY_ALL);
    }

    boolean sameColumn(BlockState s, BlockState other, int part) {
        return other==s.with(PART,part);
    }

    @Override public BlockState getStateForNeighborUpdate(BlockState s,Direction d,BlockState neighbor,
                                                          WorldAccess w,BlockPos p,BlockPos near) {
        if (d.getAxis().isVertical()) {
            int n=s.get(PART)+d.getOffsetY();
            // Metro headers can be replaced by independent LCDs. BRT part 2 is still glass.
            if (n==2 && !(this instanceof BrtEnd)) return s;
            if (n>=0 && n<=(low?1:2) && !sameColumn(s,neighbor,n)) return Blocks.AIR.getDefaultState();
        }
        return s;
    }

    @Override public void onBreak(World w,BlockPos p,BlockState s,PlayerEntity player) {
        if (!w.isClient && s.get(PART)>0 && !(PsdLcdItem.returnHeader(s) && PsdLcdItem.heldBy(player))) {
            BlockPos base=p.down(s.get(PART));
            if (sameColumn(s,w.getBlockState(base),0)) {
                if (player.isCreative()) w.setBlockState(base,Blocks.AIR.getDefaultState(),NOTIFY_ALL | SKIP_DROPS);
                else w.breakBlock(base,true,player);
            }
        }
        super.onBreak(w,p,s,player);
    }

    @Override public VoxelShape getOutlineShape(BlockState s,BlockView w,BlockPos p,ShapeContext ctx) {
        int h=low && s.get(PART)==1?9:16, depth=s.get(PART)==2?4:2;
        double y=s.get(PART)==2 && s.get(RAISED) ? 7.5 : 0;
        return switch(s.get(FACING)) {
            case EAST -> createCuboidShape(16-depth,y,0,16,h,16);
            case WEST -> createCuboidShape(0,y,0,depth,h,16);
            case SOUTH -> createCuboidShape(0,y,16-depth,16,h,16);
            default -> createCuboidShape(0,y,0,16,h,depth);
        };
    }
}
