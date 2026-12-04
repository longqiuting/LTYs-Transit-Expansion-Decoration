package dev.js.mtrheadlight.xiamen;

public final class SegmentPlanner {
   public static final int GLASS_CYCLE = 8;
   public static final int TOP_CYCLE = 12;
   public static final int SEGMENT_LENGTH = 4;

   private SegmentPlanner() {
   }

   public static SegmentPlanner.Segment forGlass(int x, int z) {
      int slot = Math.floorMod(x + z, 12);
      if (slot < 4) {
         return SegmentPlanner.Segment.ROUTE;
      } else {
         return slot < 8 ? SegmentPlanner.Segment.STATION : SegmentPlanner.Segment.DIRECTION;
      }
   }

   public static SegmentPlanner.Segment forTop(int x, int z, boolean runAlongX, boolean belowIsDoor) {
      if (belowIsDoor) {
         return SegmentPlanner.Segment.STATION;
      } else {
         return Math.floorMod(runAlongX ? x : z, 8) < 4 ? SegmentPlanner.Segment.ROUTE : SegmentPlanner.Segment.DIRECTION;
      }
   }

   public static enum Segment {
      ROUTE,
      STATION,
      DIRECTION;
   }
}
