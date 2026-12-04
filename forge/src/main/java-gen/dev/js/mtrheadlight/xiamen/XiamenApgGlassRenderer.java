package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.IBlock;
import mtr.block.IBlock.EnumSide;
import mtr.client.ClientData;
import mtr.client.IDrawing;
import mtr.data.Station;
import mtr.render.RenderAPGGlass;
import mtr.render.RenderTrains;
import mtr.render.StoredMatrixTransformations;
import mtr.render.RenderTrains.QueuedRenderLayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import mtr.render.RenderRouteBase;

public class XiamenApgGlassRenderer extends RenderAPGGlass {
   private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal();
   private static final ThreadLocal<SegmentPlanner.Segment> XM_DIRECTION = new ThreadLocal();
   private static final ThreadLocal<Boolean> XM_STATION = new ThreadLocal();

   public XiamenApgGlassRenderer(BlockEntityRenderDispatcher dispatcher) {
      super(dispatcher);
   }

   private static boolean isShenzhen(BlockState state) {
      return state != null && "shenzhen".equals(XiamenObjects.lineOf(state.getBlock()).brand);
   }

   private static boolean isPlainGlass(BlockState state) {
      if (state != null) {
         Block var2 = state.getBlock();
         if (var2 instanceof XiamenPsdBlocks.ApgGlass) {
            XiamenPsdBlocks.ApgGlass glass = (XiamenPsdBlocks.ApgGlass)var2;
            if (glass.isPlain()) {
               return true;
            }
         }
      }

      return false;
   }

   private static boolean isContentHalf(BlockState state) {
      return IBlock.getStatePropertySafe(state, HALF) == DoubleBlockHalf.UPPER;
   }

   private static RenderType mtrType(SegmentPlanner.Segment segment) {
      if (segment == null) {
         return RenderRouteBase.RenderType.NONE;
      } else {
         switch(segment) {
         case ROUTE:
            return RenderType.ROUTE;
         case STATION:
         default:
            return RenderRouteBase.RenderType.NONE;
         }
      }
   }

   protected RenderType getRenderType(BlockGetter world, BlockPos pos, BlockState state) {
      SegmentPlanner.Segment segment = SegmentPlanner.forGlass(pos.getX(), pos.getZ());
      SegmentPlanner.Segment drawSegment = isContentHalf(state) ? segment : null;
      if (isPlainGlass(state)) {
         XM_DIRECTION.remove();
         XM_STATION.remove();
         SZ_SEGMENT.remove();
         return RenderRouteBase.RenderType.NONE;
      } else if (isShenzhen(state)) {
         XM_DIRECTION.remove();
         XM_STATION.remove();
         SZ_SEGMENT.set(drawSegment);
         return RenderRouteBase.RenderType.NONE;
      } else if (drawSegment == SegmentPlanner.Segment.DIRECTION) {
         XM_STATION.remove();
         XM_DIRECTION.set(drawSegment);
         return RenderRouteBase.RenderType.NONE;
      } else if (drawSegment == SegmentPlanner.Segment.STATION) {
         XM_DIRECTION.remove();
         XM_STATION.set(Boolean.TRUE);
         return RenderRouteBase.RenderType.NONE;
      } else {
         XM_DIRECTION.remove();
         XM_STATION.remove();
         XiamenRouteScope.push(true);
         XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
         XiamenRouteScope.kind("glass");
         XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
         return mtrType(drawSegment);
      }
   }

   protected String getStationNameForRendering(long platformId) {
      Station station = (Station)ClientData.DATA_CACHE.platformIdToStation.get(platformId);
      return station == null ? null : station.name;
   }

   protected void renderAdditional(StoredMatrixTransformations storedMatrixTransformations, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (isPlainGlass(state)) {
         XM_DIRECTION.remove();
         XM_STATION.remove();
         SZ_SEGMENT.remove();
      } else if (isShenzhen(state)) {
         this.renderOwnPanel(storedMatrixTransformations, platformId, state, (SegmentPlanner.Segment)SZ_SEGMENT.get(), true, leftBlocks, rightBlocks, facing, color, light);
      } else {
         SegmentPlanner.Segment xiamenDirection = (SegmentPlanner.Segment)XM_DIRECTION.get();
         if (xiamenDirection != null) {
            XM_DIRECTION.remove();
            this.renderOwnPanel(storedMatrixTransformations, platformId, state, xiamenDirection, false, leftBlocks, rightBlocks, facing, color, light);
         } else if (Boolean.TRUE.equals(XM_STATION.get())) {
            XM_STATION.remove();
            this.renderStationNamePanel(storedMatrixTransformations, platformId, state, leftBlocks, rightBlocks, facing, color, light);
         } else {
            try {
               super.renderAdditional(storedMatrixTransformations, platformId, state, leftBlocks, rightBlocks, facing, color, light);
            } finally {
               XiamenRouteScope.pop();
            }

         }
      }
   }

   private void renderOwnPanel(StoredMatrixTransformations stored, long platformId, BlockState state, SegmentPlanner.Segment segment, boolean shenzhen, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (segment != null && IBlock.getStatePropertySafe(state, SIDE_EXTENDED) != EnumSide.SINGLE) {
         float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
         float height = 1.0F - this.topPadding - this.bottomPadding;
         if (width > 0.0F && height > 0.0F) {
            float aspect = width / height;
            int arrowDirection = XiamenRouteScope.arrowOf(state);
            ResourceLocation texture;
            switch(segment) {
            case ROUTE:
            default:
               texture = ShenzhenRouteCache.routeMap(platformId, arrowDirection, aspect, false);
               break;
            case STATION:
               texture = ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, false);
               break;
            case DIRECTION:
               texture = shenzhen ? ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, false) : ShenzhenRouteCache.xiamenDirectionArrow(platformId, arrowDirection, aspect, false);
            }

            if (texture != null) {
               this.drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width);
            }

            this.renderColorStrip(stored, platformId, state, facing, color, light);
         }
      }
   }

   private void renderStationNamePanel(StoredMatrixTransformations stored, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) != EnumSide.SINGLE) {
         if (ClientData.DATA_CACHE.platformIdToStation.get(platformId) != null) {
            float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
            float height = 1.0F - this.topPadding - this.bottomPadding;
            if (width > 0.0F && height > 0.0F) {
               ResourceLocation texture = ClientData.DATA_CACHE.getSingleRowStationName(platformId, width / height).resourceLocation;
               if (texture != null) {
                  this.drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width);
               }

               this.renderColorStrip(stored, platformId, state, facing, color, light);
            }
         }
      }
   }

   private void drawPanel(StoredMatrixTransformations stored, ResourceLocation texture, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width) {
      RenderTrains.scheduleRender(texture, false, QueuedRenderLayer.EXTERIOR, (matrices, vertexConsumer) -> {
         stored.transform(matrices);
         IDrawing.drawTexture(matrices, vertexConsumer, leftBlocks == 0 ? this.sidePadding : 0.0F, this.topPadding, 0.0F, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), 1.0F - this.bottomPadding, 0.0F, ((float)leftBlocks - (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)rightBlocks + (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);
         matrices.popPose();
      });
   }

   private void renderColorStrip(StoredMatrixTransformations stored, long platformId, BlockState state, Direction facing, int color, int light) {
      try {
         boolean isLeft = this.isLeft(state);
         boolean isRight = this.isRight(state);
         ResourceLocation strip = ClientData.DATA_CACHE.getColorStrip(platformId).resourceLocation;
         RenderTrains.scheduleRender(strip, false, QueuedRenderLayer.EXTERIOR, (matrices, vertexConsumer) -> {
            stored.transform(matrices);
            IDrawing.drawTexture(matrices, vertexConsumer, isLeft ? this.sidePadding : 0.0F, 0.75F, 0.0F, isRight ? 1.0F - this.sidePadding : 1.0F, 0.78125F, 0.0F, facing, color, light);
            IDrawing.drawTexture(matrices, vertexConsumer, isRight ? 1.0F - this.sidePadding : 1.0F, 0.75F, 0.125F, isLeft ? this.sidePadding : 0.0F, 0.78125F, 0.125F, facing, color, light);
            matrices.popPose();
         });
      } catch (Throwable var11) {
      }

   }

   private static boolean leftward(int arrowDirection) {
      return (arrowDirection & 1) != 0 && (arrowDirection & 2) == 0;
   }
}
