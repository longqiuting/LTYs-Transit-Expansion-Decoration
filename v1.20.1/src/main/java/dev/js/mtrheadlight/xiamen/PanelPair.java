package dev.js.mtrheadlight.xiamen;

import mtr.block.BlockAPGGlass;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import mtr.block.IBlock.EnumSide;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.BlockView;
import static net.minecraft.state.property.Properties.HORIZONTAL_FACING;
import static dev.js.mtrheadlight.xiamen.ReturnWall.PART;

/** A brush edits two complete columns. Positions refer to the fascia (APG upper panel). */
final class PanelPair {
    private PanelPair() {}

    static EnumSide side(BlockState s) {
        if (s.getBlock() instanceof EscapeDoor door) {
            // The unused (false,true) combination is a middle panel. Preserve both legacy end states.
            if (!s.get(EscapeDoor.JOINED)) return s.get(EscapeDoor.OUTER) ? EnumSide.MIDDLE : EnumSide.SINGLE;
            // Old saves paired each leaf towards its latch.
            return door.left != s.get(EscapeDoor.OUTER) ? EnumSide.LEFT : EnumSide.RIGHT;
        }
        return s.get(IBlock.SIDE_EXTENDED);
    }

    static int step(EnumSide side) {
        return side == EnumSide.LEFT ? 1 : side == EnumSide.RIGHT ? -1 : 0;
    }

    static boolean linked(EnumSide s,int sign) {
        return s==EnumSide.MIDDLE || step(s)==sign;
    }

    static EnumSide edge(EnumSide s,int sign,boolean link) {
        boolean left=sign<0 ? link : linked(s,-1);
        boolean right=sign>0 ? link : linked(s,1);
        return left ? (right ? EnumSide.MIDDLE : EnumSide.RIGHT) : (right ? EnumSide.LEFT : EnumSide.SINGLE);
    }

    static boolean compatible(BlockState a, BlockState b) {
        if (a.getBlock() instanceof XiamenPsdBlocks.Glass)
            return b.isOf(a.getBlock()) && b.get(IBlock.HALF)==DoubleBlockHalf.UPPER && a.get(HORIZONTAL_FACING)==b.get(HORIZONTAL_FACING);
        if (!(b.getBlock() instanceof XiamenPsdBlocks.Top || b.getBlock() instanceof EscapeDoor
                || b.getBlock() instanceof XiamenPsdBlocks.ApgGlass)) return false;
        if (a.get(HORIZONTAL_FACING) != b.get(HORIZONTAL_FACING)) return false;
        if (b.getBlock() instanceof EscapeDoor d && b.get(PART)!=d.panelPart()) return false;
        if (b.getBlock() instanceof XiamenPsdBlocks.ApgGlass && b.get(IBlock.HALF)!=DoubleBlockHalf.UPPER) return false;
        if (low(a)!=low(b)) return false;
        if (low(a) && !(a.getBlock() instanceof EscapeDoor || b.getBlock() instanceof EscapeDoor)) return a.isOf(b.getBlock());
        if (a.getBlock() instanceof XiamenPsdBlocks.ApgGlass ga && ga.isPlain()
                || b.getBlock() instanceof XiamenPsdBlocks.ApgGlass gb && gb.isPlain()) return false;
        return XiamenObjects.lineOf(a.getBlock()) == XiamenObjects.lineOf(b.getBlock());
    }

    private static boolean low(BlockState s) {
        return s.getBlock() instanceof XiamenPsdBlocks.ApgGlass || s.getBlock() instanceof EscapeDoor d && d.low;
    }

    private static boolean complete(World w, BlockPos p, BlockState panel) {
        if (panel.getBlock() instanceof EscapeDoor door)
            return door.low ? door.sameColumn(panel,w.getBlockState(p.down()),0)
                    : door.sameColumn(panel,w.getBlockState(p.down()),1) && door.sameColumn(panel,w.getBlockState(p.down(2)),0);
        boolean low = panel.getBlock() instanceof XiamenPsdBlocks.ApgGlass;
        BlockState upper = low ? panel : w.getBlockState(p.down());
        if (!low && (!(upper.getBlock() instanceof XiamenPsdBlocks.Glass glass)
                || glass.line() != XiamenObjects.lineOf(panel.getBlock()))) return false;
        BlockState lower = w.getBlockState(p.down(low ? 1 : 2));
        return lower.isOf(upper.getBlock()) && lower.get(IBlock.HALF) == DoubleBlockHalf.LOWER
                && upper.get(IBlock.HALF) == DoubleBlockHalf.UPPER
                && upper.get(HORIZONTAL_FACING) == panel.get(HORIZONTAL_FACING)
                && lower.get(HORIZONTAL_FACING) == panel.get(HORIZONTAL_FACING);
    }

    private static boolean candidate(World w, BlockState panel, BlockPos p) {
        BlockState other = w.getBlockState(p);
        return compatible(panel,other) && complete(w,p,other);
    }

    // The glass frame is independent of the fascia beside an escape leaf.
    static EnumSide headerSide(BlockView world,BlockPos pos,BlockState previous,EnumSide glass) {
        Direction right=previous.get(HORIZONTAL_FACING).rotateYClockwise();
        for(int d=-1;d<=1;d+=2) {
            if (!linked(side(previous),d) || linked(glass,d)) continue;
            var near=world.getBlockState(pos.offset(right,d));
            if (near.getBlock() instanceof EscapeDoor && compatible(previous,near) && linked(side(near),-d))
                glass=edge(glass,d,true);
        }
        return glass;
    }

    // Follow only reciprocal links. An adjacent sliding door or unbrushed seam always ends the run.
    static int span(BlockView world, BlockPos pos, BlockState panel, int sign) {
        var dir=sign>0?panel.get(HORIZONTAL_FACING).rotateYClockwise():panel.get(HORIZONTAL_FACING).rotateYCounterclockwise();
        int length=0;
        while (linked(side(panel),sign)) {
            if (++length>512) return -1;
            pos=pos.offset(dir);
            if(world instanceof World w && !w.isChunkLoaded(pos))return -1;
            var next=world.getBlockState(pos);
            if (!compatible(panel,next) || !linked(side(next),-sign)) return -1;
            if (next.getBlock() instanceof XiamenPsdBlocks.Top &&
                    !(world.getBlockState(pos.down()).getBlock() instanceof XiamenPsdBlocks.Glass)) return -1;
            panel=next;
        }
        return length;
    }

    private static net.minecraft.state.property.IntProperty arrow(BlockState s) {
        return s.getBlock() instanceof XiamenPsdBlocks.ApgGlass ? BlockAPGGlass.ARROW_DIRECTION : BlockPSDTop.ARROW_DIRECTION;
    }

    static ActionResult brush(World w, BlockPos p, PlayerEntity player, BlockHitResult hit, boolean fascia) {
        if (!player.canModifyBlocks()) return ActionResult.PASS;
        if (w.isClient) return ActionResult.SUCCESS;
        BlockState panel=w.getBlockState(p);
        if (panel.getBlock() instanceof XiamenPsdBlocks.Glass || !compatible(panel,panel) || !complete(w,p,panel)) return ActionResult.CONSUME;
        Direction right=panel.get(HORIZONTAL_FACING).rotateYClockwise();
        double x=(hit.getPos().x-p.getX()-.5)*right.getOffsetX() + (hit.getPos().z-p.getZ()-.5)*right.getOffsetZ();
        int sign=x<0?-1:1;
        boolean disconnect=player.isSneaking();
        if (disconnect && !linked(side(panel),sign) && !candidate(w,panel,p.offset(right,sign))) sign=-sign;
        if (!disconnect && !candidate(w,panel,p.offset(right,sign))) sign=-sign;
        BlockPos q=p.offset(right,sign);

        // The centre edits a connected display. Keep edge clicks for joining and reversing it.
        if(!disconnect && fascia && Math.abs(x)<.24 && side(panel)!=EnumSide.SINGLE){
            BrtFitting.openBoard(w,p,player);
            return ActionResult.CONSUME;
        }
        if (!disconnect && fascia && linked(side(panel),sign)) {
            int l=span(w,p,panel,-1), r=span(w,p,panel,1);
            if (l>=0 && r>=0) {
                var first=w.getBlockState(p.offset(right,-l));
                int next=first.cycle(arrow(first)).get(arrow(first));
                for (int k=-l;k<=r;k++) {
                    var at=p.offset(right,k);
                    var current=w.getBlockState(at);
                    w.setBlockState(at,current.with(arrow(current),next),Block.NOTIFY_LISTENERS);
                }
                return ActionResult.CONSUME;
            }
        }
        if (!candidate(w,panel,q)) {
            if (disconnect && linked(side(panel),sign)) {
                write(w,p,sign,false,false);
                return ActionResult.CONSUME;
            }
            if (fascia && panel.contains(XiamenPsdBlocks.SINGLE_MAP))
                w.setBlockState(p,disconnect ? panel.with(XiamenPsdBlocks.SINGLE_MAP,false) : panel.cycle(XiamenPsdBlocks.SINGLE_MAP),Block.NOTIFY_LISTENERS);
            return ActionResult.CONSUME;
        }
        var other=w.getBlockState(q);
        // One brush stroke spans the two internal joints of a three-cell opening only.
        if (panel.getBlock() instanceof EscapeDoor d && d.wide && other.getBlock() instanceof EscapeDoor o && o.wide
                && d.center(panel)!=o.center(other)) {
            var mid=d.center(panel)?p:q;
            var middle=w.getBlockState(mid);
            var shared=(EscapeDoor)middle.getBlock();
            if (shared.owner(w,middle,mid,true)!=null && shared.owner(w,middle,mid,false)!=null) {
                join(w,mid.offset(right,-1),mid,right,1,!disconnect);
                join(w,mid,mid.offset(right),right,1,!disconnect);
                return ActionResult.CONSUME;
            }
        }
        join(w,p,q,right,sign,!disconnect);
        return ActionResult.CONSUME;
    }

    private static void join(World w,BlockPos p,BlockPos q,Direction right,int sign,boolean connect) {
        var panel=w.getBlockState(p);
        var other=w.getBlockState(q);
        boolean headerOnly=panel.getBlock() instanceof EscapeDoor || other.getBlock() instanceof EscapeDoor;
        if (linked(side(panel),sign)==connect && linked(side(other),-sign)==connect) return;
        // Publish only the selected edge. In particular, adding B-C must retain A-B and C-D.
        write(w,p,sign,connect,headerOnly);
        write(w,q,-sign,connect,headerOnly);
        if (connect) {
            // If two existing runs are merged, keep the left run's direction even after a later split.
            var from=sign>0?p:q;
            var to=sign>0?q:p;
            var a=w.getBlockState(from);
            var b=w.getBlockState(to);
            int value=linked(side(a),-1) ? a.get(arrow(a)) : b.get(arrow(b));
            if (a.get(arrow(a))!=value) w.setBlockState(from,a.with(arrow(a),value),Block.NOTIFY_LISTENERS);
            if (b.get(arrow(b))!=value) {
                int last=Math.max(0,span(w,to,b,1));
                for (int k=0;k<=last;k++) {
                    var at=to.offset(right,k);
                    var current=w.getBlockState(at);
                    w.setBlockState(at,current.with(arrow(current),value),Block.NOTIFY_LISTENERS);
                }
            }
        }
    }

    private static void write(World w,BlockPos p,int sign,boolean connect,boolean headerOnly) {
        var panel=w.getBlockState(p);
        if (panel.getBlock() instanceof EscapeDoor door) {
            w.setBlockState(p,door.withSide(panel,edge(side(panel),sign,connect)),Block.NOTIFY_LISTENERS);
            return;
        }
        int bottom=panel.getBlock() instanceof XiamenPsdBlocks.Top ? 2 : 1;
        for (int y=bottom;y>=0;y--) {
            BlockPos at=p.down(y);
            var current=w.getBlockState(at);
            var next=current.with(IBlock.SIDE_EXTENDED,edge(side(current),sign,connect && (y==0 || !headerOnly)));
            if (next.contains(XiamenPsdBlocks.SINGLE_MAP)) next=next.with(XiamenPsdBlocks.SINGLE_MAP,false);
            if (next!=current) w.setBlockState(at,next,Block.NOTIFY_LISTENERS);
        }
    }

    static BlockState afterRemoval(BlockState s, Direction d, BlockState neighbor) {
        if (!(s.getBlock() instanceof XiamenPsdBlocks.Glass || s.getBlock() instanceof XiamenPsdBlocks.ApgGlass)) return s;
        Direction right=s.get(HORIZONTAL_FACING).rotateYClockwise();
        if (d!=right && d!=right.getOpposite()) return s;
        if (s.getBlock() instanceof XiamenPsdBlocks.ApgGlass && s.get(IBlock.HALF)==DoubleBlockHalf.UPPER
                && neighbor.getBlock() instanceof EscapeDoor && compatible(s,neighbor)) return s;
        if (neighbor.isOf(s.getBlock()) && neighbor.get(HORIZONTAL_FACING)==s.get(HORIZONTAL_FACING)
                && neighbor.get(IBlock.HALF)==s.get(IBlock.HALF)) return s;
        return s.with(IBlock.SIDE_EXTENDED,edge(side(s),d==right?1:-1,false));
    }
}
