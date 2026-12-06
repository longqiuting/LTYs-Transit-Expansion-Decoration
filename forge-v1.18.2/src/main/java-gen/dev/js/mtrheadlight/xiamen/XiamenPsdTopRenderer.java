package dev.js.mtrheadlight.xiamen;

import mtr.render.RenderRouteBase;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.BlockPSDAPGBase;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.block.BlockPSDAPGGlassEndBase;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import mtr.block.BlockPSDTop.EnumPersistent;
import mtr.block.IBlock.EnumSide;
import mtr.client.IDrawing;
import mtr.render.RenderPSDTop;
import mtr.render.RenderTrains;
import mtr.render.StoredMatrixTransformations;
import mtr.render.RenderTrains.QueuedRenderLayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class XiamenPsdTopRenderer extends RenderPSDTop {
   private static final ThreadLocal<SegmentPlanner.Segment> SEGMENT = new ThreadLocal();
   private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal();

   public XiamenPsdTopRenderer(BlockEntityRenderDispatcher dispatcher) {
      super(dispatcher);
   }

   private static boolean isShenzhen(BlockState state) {
      return state != null && "shenzhen".equals(XiamenObjects.lineOf(state.getBlock()).brand);
   }

   private static SegmentPlanner.Segment segmentOf(BlockGetter world, BlockPos pos, BlockState state) {
      EnumPersistent persistent = (EnumPersistent)IBlock.getStatePropertySafe(state, BlockPSDTop.PERSISTENT);
      if (persistent == EnumPersistent.NONE && world.getBlockState(pos.below()).getBlock() instanceof BlockPSDAPGGlassEndBase) {
         return null;
      } else {
         Direction facing = (Direction)IBlock.getStatePropertySafe(state, BlockStateProperties.HORIZONTAL_FACING);
         boolean runAlongX = facing.getAxis() == Axis.Z;
         return SegmentPlanner.forTop(pos.getX(), pos.getZ(), runAlongX, isAboveDoor(world, pos));
      }
   }

   private static boolean isAboveDoor(BlockGetter world, BlockPos pos) {
      BlockPos cursor = pos;

      for(int i = 0; i < 3; ++i) {
         cursor = cursor.below();
         BlockState below = world.getBlockState(cursor);
         Block block = below.getBlock();
         if (block instanceof BlockPSDAPGDoorBase) {
            return true;
         }

         if (!(block instanceof BlockPSDAPGBase) && !below.isAir()) {
            return false;
         }
      }

      return false;
   }

   protected RenderType getRenderType(BlockGetter world, BlockPos pos, BlockState state) {
      if (isShenzhen(state)) {
         SEGMENT.remove();
         SZ_SEGMENT.set(segmentOf(world, pos, state));
         return RenderRouteBase.RenderType.NONE;
      } else {
         SZ_SEGMENT.remove();
         SEGMENT.set(segmentOf(world, pos, state));
         XiamenRouteScope.push(true);
         XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
         XiamenRouteScope.kind("top");
         XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
         return RenderRouteBase.RenderType.NONE;
      }
   }

   protected void renderAdditional(StoredMatrixTransformations storedMatrixTransformations, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (isShenzhen(state)) {
         SegmentPlanner.Segment szSegment = (SegmentPlanner.Segment)SZ_SEGMENT.get();
         SZ_SEGMENT.remove();
         this.renderShenzhenPanel(storedMatrixTransformations, platformId, state, szSegment, leftBlocks, rightBlocks, facing, color, light);
      } else {
         try {
            SegmentPlanner.Segment segment = (SegmentPlanner.Segment)SEGMENT.get();
            if (segment != null) {
               this.drawPanel(storedMatrixTransformations, platformId, state, segment, leftBlocks, rightBlocks, facing, color, light);
            }

            super.renderAdditional(storedMatrixTransformations, platformId, state, leftBlocks, rightBlocks, facing, color, light);
         } finally {
            SEGMENT.remove();
            XiamenRouteScope.pop();
         }

      }
   }

   private void renderShenzhenPanel(StoredMatrixTransformations stored, long platformId, BlockState state, SegmentPlanner.Segment segment, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) != EnumSide.SINGLE) {
         float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
         float height = 1.0F - this.topPadding - this.bottomPadding;
         if (segment != null && width > 0.0F && height > 0.0F) {
            float aspect = width / height;
            int arrowDirection = XiamenRouteScope.arrowOf(state);
            ResourceLocation texture;
            switch(segment) {
            case ROUTE:
               texture = ShenzhenRouteCache.routeMap(platformId, arrowDirection, aspect, true);
               break;
            case DIRECTION:
               texture = ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, true);
               break;
            case STATION:
            default:
               texture = ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, true);
            }

            if (texture != null) {
               RenderTrains.scheduleRender(texture, false, QueuedRenderLayer.EXTERIOR, (matrices, vertexConsumer) -> {
                  stored.transform(matrices);
                  IDrawing.drawTexture(matrices, vertexConsumer, leftBlocks == 0 ? this.sidePadding : 0.0F, this.topPadding, 0.0F, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), 1.0F - this.bottomPadding, 0.0F, ((float)leftBlocks - (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)rightBlocks + (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);
                  matrices.popPose();
               });
            }

            super.renderAdditional(stored, platformId, state, leftBlocks, rightBlocks, facing, color, light);
         } else {
            super.renderAdditional(stored, platformId, state, leftBlocks, rightBlocks, facing, color, light);
         }
      }
   }

   private void drawPanel(StoredMatrixTransformations stored, long platformId, BlockState state, SegmentPlanner.Segment segment, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) != EnumSide.SINGLE) {
         float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
         float height = 1.0F - this.topPadding - this.bottomPadding;
         if (width > 0.0F && height > 0.0F) {
            float aspect = width / height;
            int arrowDirection = XiamenRouteScope.arrowOf(state);
            ResourceLocation texture;
            switch(segment) {
            case STATION:
               // 自绘「透明底 + 黑字」两行站名（与 1.20.1 的 RouteMapGenerator#generateStationName 同版式）；
               // MTR 3.2.2 的白底单行图贴在吊板上就是一块大白板，不再使用。
               texture = XiamenPanelCache.stationPlate(platformId, aspect, true);
               break;
            case DIRECTION:
               texture = ShenzhenRouteCache.xiamenDirectionArrow(platformId, arrowDirection, aspect, true);
               break;
            case ROUTE:
            default:
               texture = XiamenPanelCache.topPanel(platformId, arrowDirection, aspect);
               if (texture == null) {
                  texture = XiamenPanelCache.mtrRouteMap(platformId, (arrowDirection & 3) == 2, aspect, true);
               }
            }

            if (texture != null) {
               RenderTrains.scheduleRender(texture, false, QueuedRenderLayer.EXTERIOR, (matrices, vertexConsumer) -> {
                  stored.transform(matrices);
                  IDrawing.drawTexture(matrices, vertexConsumer, leftBlocks == 0 ? this.sidePadding : 0.0F, this.topPadding, 0.0F, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), 1.0F - this.bottomPadding, 0.0F, ((float)leftBlocks - (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)rightBlocks + (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);
                  matrices.popPose();
               });
            }
         }
      }
   }
}
