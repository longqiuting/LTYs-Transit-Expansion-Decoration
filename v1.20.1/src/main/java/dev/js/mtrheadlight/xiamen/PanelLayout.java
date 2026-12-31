package dev.js.mtrheadlight.xiamen;

import net.minecraft.block.BlockState;
import net.minecraft.world.World;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/** One texture per connected board. Short sections retain the original positional cycle. */
record PanelLayout(BlockPos anchor, int index, int width, SegmentPlanner.Segment segment) {
    record Span(int left,int right) {}
    private static final Span SINGLE=new Span(0,0);
    private static final java.util.Map<Long,Span> columns=new java.util.HashMap<>();
    private static java.lang.ref.WeakReference<World> owner=new java.lang.ref.WeakReference<>(null);
    private static long tick;

    // Client render thread only. Scan each run once per tick, even if every tile is in view.
    static Span span(World world,BlockPos pos,BlockState state) {
        if (PanelPair.side(state)==mtr.block.IBlock.EnumSide.SINGLE) return SINGLE;
        if (owner.get()!=world || tick!=world.getTime()) {
            columns.clear();
            tick=world.getTime();
            if (owner.get()!=world) owner=new java.lang.ref.WeakReference<>(world);
        }
        Span cached=columns.get(pos.asLong());
        if (cached!=null) return cached;
        int l=PanelPair.span(world,pos,state,-1),r=PanelPair.span(world,pos,state,1);
        if (l<0 || r<0) return new Span(l,r);
        var right=state.get(net.minecraft.state.property.Properties.HORIZONTAL_FACING).rotateYClockwise();
        for (int k=-l;k<=r;k++) columns.put(pos.offset(right,k).asLong(),new Span(l+k,r-k));
        return columns.get(pos.asLong());
    }

    static PanelLayout at(BlockPos pos, Direction facing, int left, int right, boolean top) {
        int total=left+right+1;
        if (left<0 || right<0 || total<2) return null;
        int width=total, index=left;
        BlockPos anchor=pos.offset(facing.rotateYCounterclockwise(),index);
        var segment=top ? SegmentPlanner.forTop(anchor.getX(),anchor.getZ(),facing.getOffsetX()==0,false)
                        : SegmentPlanner.forGlass(anchor.getX(),anchor.getZ());
        if(total>SegmentPlanner.SEGMENT_LENGTH)segment=SegmentPlanner.Segment.ROUTE;
        return new PanelLayout(anchor,index,width,segment);
    }
}
