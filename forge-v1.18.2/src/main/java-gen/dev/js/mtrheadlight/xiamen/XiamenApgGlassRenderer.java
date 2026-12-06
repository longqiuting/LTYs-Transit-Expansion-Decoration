package dev.js.mtrheadlight.xiamen;

import mtr.render.RenderRouteBase;

import dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache;
import mtr.block.IBlock;
import mtr.block.IBlock.EnumSide;
import mtr.client.ClientData;
import mtr.client.IDrawing;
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

public class XiamenApgGlassRenderer extends RenderAPGGlass {
   private static final ThreadLocal<SegmentPlanner.Segment> SEGMENT = new ThreadLocal();
   private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal();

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

   protected RenderType getRenderType(BlockGetter world, BlockPos pos, BlockState state) {
      SegmentPlanner.Segment segment = SegmentPlanner.forGlass(pos.getX(), pos.getZ());
      SegmentPlanner.Segment drawSegment = isContentHalf(state) ? segment : null;
      if (isPlainGlass(state)) {
         SEGMENT.remove();
         SZ_SEGMENT.remove();
         return RenderRouteBase.RenderType.NONE;
      } else if (isShenzhen(state)) {
         SEGMENT.remove();
         SZ_SEGMENT.set(drawSegment);
         return RenderRouteBase.RenderType.NONE;
      } else {
         SZ_SEGMENT.remove();
         SEGMENT.set(drawSegment);
         XiamenRouteScope.push(true);
         XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
         XiamenRouteScope.kind("glass");
         XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
         return RenderRouteBase.RenderType.NONE;
      }
   }

   protected void renderAdditional(StoredMatrixTransformations storedMatrixTransformations, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (isPlainGlass(state)) {
         SEGMENT.remove();
         SZ_SEGMENT.remove();
      } else if (isShenzhen(state)) {
         SegmentPlanner.Segment szSegment = (SegmentPlanner.Segment)SZ_SEGMENT.get();
         SZ_SEGMENT.remove();
         this.renderShenzhenPanel(storedMatrixTransformations, platformId, state, szSegment, leftBlocks, rightBlocks, facing, color, light);
      } else {
         try {
            SegmentPlanner.Segment segment = (SegmentPlanner.Segment)SEGMENT.get();
            if (segment != null) {
               if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) == EnumSide.SINGLE) {
                  return;
               }

               float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
               float height = 1.0F - this.topPadding - this.bottomPadding;
               if (width > 0.0F && height > 0.0F) {
                  float aspect = width / height;
                  int arrowDirection = XiamenRouteScope.arrowOf(state);
                  ResourceLocation texture;
                  switch(segment) {
                  case STATION:
                     // 自绘「白底 + 黑字」两行站名（与 1.20.1 的 generateStationName 同版式）；
                     // 拿不到站名时退回 MTR 那张白底单行图。
                     texture = XiamenPanelCache.stationPlate(platformId, aspect, false);
                     if (texture == null) {
                        texture = XiamenPanelCache.stationName(platformId, aspect);
                     }
                     break;
                  case DIRECTION:
                     texture = XiamenPanelCache.directionPanel(platformId, arrowDirection, aspect);
                     break;
                  case ROUTE:
                  default:
                     texture = XiamenPanelCache.glassPanel(platformId, arrowDirection, aspect);
                  }

                  if (texture == null) {
                     texture = XiamenPanelCache.mtrRouteMap(platformId, arrowDirection == 2, aspect, false);
                  }

                  if (texture != null) {
                     this.drawPanel(storedMatrixTransformations, texture, leftBlocks, rightBlocks, facing, color, light, width);
                  }

                  // 背面（玻璃另一侧）：每一格都画厦门款站名板，与正面是什么段无关。
                  this.drawBackStationName(storedMatrixTransformations, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);

                  this.renderColorStrip(storedMatrixTransformations, platformId, state, facing, color, light);
                  return;
               }

               return;
            }
         } finally {
            SEGMENT.remove();
            XiamenRouteScope.pop();
         }

      }
   }

   private void renderShenzhenPanel(StoredMatrixTransformations stored, long platformId, BlockState state, SegmentPlanner.Segment segment, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (segment != null && IBlock.getStatePropertySafe(state, SIDE_EXTENDED) != EnumSide.SINGLE) {
         float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
         float height = 1.0F - this.topPadding - this.bottomPadding;
         if (width > 0.0F && height > 0.0F) {
            float aspect = width / height;
            int arrowDirection = XiamenRouteScope.arrowOf(state);
            ResourceLocation texture;
            switch(segment) {
            case STATION:
               texture = ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, false);
               break;
            case DIRECTION:
               texture = ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, false);
               break;
            case ROUTE:
            default:
               texture = ShenzhenRouteCache.routeMap(platformId, arrowDirection, aspect, false);
            }

            if (texture != null) {
               this.drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width);
            }

            // 背面（玻璃另一侧）：每一格都画厦门款站名板。
            this.drawBackStationName(stored, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);

            this.renderColorStrip(stored, platformId, state, facing, color, light);
         }
      }
   }

   /** 玻璃背面那一层：每一格都画厦门款站名板（z = 0.125，左右切片与 u 一起对调 → 字是正的）。 */
   private void drawBackStationName(StoredMatrixTransformations stored, long platformId, float aspect, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width) {
      ResourceLocation back = ShenzhenRouteCache.xiamenStationPanel(platformId, 0, aspect, false);
      if (back != null) {
         this.drawPanel(stored, back, leftBlocks, rightBlocks, facing, color, light, width, true);
      }

   }

   private void drawPanel(StoredMatrixTransformations stored, ResourceLocation texture, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width) {
      this.drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width, false);
   }

   /** 画一层面板：正面（z = 0）或背面（z = 0.125，左右切片与 u 一起对调）。 */
   private void drawPanel(StoredMatrixTransformations stored, ResourceLocation texture, int leftBlocks, int rightBlocks, Direction facing, int color, int light, float width, boolean back) {
      float z = back ? 0.125F : 0.0F;
      RenderTrains.scheduleRender(texture, false, QueuedRenderLayer.EXTERIOR, (matrices, vertexConsumer) -> {
         stored.transform(matrices);
         if (back) {
            IDrawing.drawTexture(matrices, vertexConsumer, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), this.topPadding, z, leftBlocks == 0 ? this.sidePadding : 0.0F, 1.0F - this.bottomPadding, z, ((float)rightBlocks - (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)leftBlocks + (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);
         } else {
            IDrawing.drawTexture(matrices, vertexConsumer, leftBlocks == 0 ? this.sidePadding : 0.0F, this.topPadding, z, 1.0F - (rightBlocks == 0 ? this.sidePadding : 0.0F), 1.0F - this.bottomPadding, z, ((float)leftBlocks - (leftBlocks == 0 ? 0.0F : this.sidePadding)) / width, 0.0F, (width - (float)rightBlocks + (rightBlocks == 0 ? 0.0F : this.sidePadding)) / width, 1.0F, facing, color, light);
         }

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
}
