package dev.js.mtrheadlight.xiamen;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** Saved on every column so breaking a seam leaves both halves configured. */
record PanelSelection(long route,long platform,int page) {
    static final PanelSelection AUTO=new PanelSelection(0,0,0);
    SegmentPlanner.Segment mode(SegmentPlanner.Segment legacy){
        return route==0?legacy:page==1?SegmentPlanner.Segment.DIRECTION:SegmentPlanner.Segment.ROUTE;
    }
    interface Host {
        PanelSelection selection();
        void selection(PanelSelection value);
    }
    static PanelSelection at(World world,BlockPos pos) {
        return world.isChunkLoaded(pos) && world.getBlockEntity(pos) instanceof Host panel ? panel.selection() : AUTO;
    }
    static PanelSelection read(NbtCompound n){
        long route=n.getLong("PanelRoute");
        return route==0?AUTO:new PanelSelection(route,n.getLong("PanelPlatform"),Math.max(0,n.getInt("PanelPage")));
    }
    void write(NbtCompound n){
        n.putLong("PanelRoute",route);
        if(route==0)return;
        n.putLong("PanelPlatform",platform);n.putInt("PanelPage",page);
    }
    void apply(BlockEntity e){
        ((Host)e).selection(this);
        e.markDirty();
        var world=e.getWorld();
        if(world!=null)world.updateListeners(e.getPos(),e.getCachedState(),e.getCachedState(),Block.NOTIFY_LISTENERS);
    }
}
