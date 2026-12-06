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

// 半高 APG 玻璃（Forge 1.20.1 / MTR 3.6.6.1，与 Fabric 1.20.1 同代）：
//   厦门 —— 正面按 SegmentPlanner 的 12 格三循环分段（线路图交 MTR、站名 / 方向自绘），
//           背面每一格（上半格）都补一张厦门款站名板；不调 super（否则 MTR 会在 z=0.125
//           再画它自己的单行站名，正好盖住背面这张）。
//   深圳 —— 三档全部自绘（贴图来自 ShenzhenRouteCache），背面同样补厦门款站名板。
// 内容只落在上半格（isContentHalf），下半格不画。
public class XiamenApgGlassRenderer extends RenderAPGGlass {
   private static final ThreadLocal<SegmentPlanner.Segment> SZ_SEGMENT = new ThreadLocal();
   private static final ThreadLocal<SegmentPlanner.Segment> XM_DIRECTION = new ThreadLocal();
   private static final ThreadLocal<Boolean> XM_STATION = new ThreadLocal();
   /** 这一次渲染有没有 push XiamenRouteScope（只有线路图段会 push）；不调 super 后必须自己 pop。 */
   private static final ThreadLocal<Boolean> XM_SCOPE = new ThreadLocal();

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
         case DIRECTION:
         default:
            return RenderRouteBase.RenderType.NONE;
         }
      }
   }

   /** 清掉三个厦门 ThreadLocal（不动已经 push 的作用域，作用域只在 ROUTE 那条路上）。 */
   private static void clearXiamenState() {
      XM_DIRECTION.remove();
      XM_STATION.remove();
      XM_SCOPE.remove();
   }

   protected RenderType getRenderType(BlockGetter world, BlockPos pos, BlockState state) {
      SegmentPlanner.Segment segment = SegmentPlanner.forGlass(pos.getX(), pos.getZ());
      SegmentPlanner.Segment drawSegment = isContentHalf(state) ? segment : null;
      if (isPlainGlass(state)) {
         clearXiamenState();
         SZ_SEGMENT.remove();
         return RenderRouteBase.RenderType.NONE;
      } else if (isShenzhen(state)) {
         clearXiamenState();
         SZ_SEGMENT.set(drawSegment);
         return RenderRouteBase.RenderType.NONE;
      }

      SZ_SEGMENT.remove();
      if (drawSegment == SegmentPlanner.Segment.DIRECTION) {
         XM_STATION.remove();
         XM_SCOPE.remove();
         XM_DIRECTION.set(drawSegment);
         return RenderRouteBase.RenderType.NONE;
      } else if (drawSegment == SegmentPlanner.Segment.STATION) {
         XM_DIRECTION.remove();
         XM_SCOPE.remove();
         XM_STATION.set(Boolean.TRUE);
         return RenderRouteBase.RenderType.NONE;
      } else {
         XM_DIRECTION.remove();
         XM_STATION.remove();
         XiamenRouteScope.push(true);
         XiamenRouteScope.brand(XiamenObjects.lineOf(state.getBlock()).brand);
         XiamenRouteScope.kind("glass");
         XiamenRouteScope.arrow(XiamenRouteScope.arrowOf(state));
         XM_SCOPE.set(Boolean.TRUE);
         return mtrType(drawSegment);
      }
   }

   protected void renderAdditional(StoredMatrixTransformations storedMatrixTransformations, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (isPlainGlass(state)) {
         clearXiamenState();
         SZ_SEGMENT.remove();
         return;
      }

      if (isShenzhen(state)) {
         SegmentPlanner.Segment segment = (SegmentPlanner.Segment)SZ_SEGMENT.get();
         SZ_SEGMENT.remove();
         this.renderOwnPanel(storedMatrixTransformations, platformId, state, segment, true, leftBlocks, rightBlocks, facing, color, light);
         return;
      }

      SegmentPlanner.Segment xiamenDirection = (SegmentPlanner.Segment)XM_DIRECTION.get();
      boolean xiamenStation = Boolean.TRUE.equals(XM_STATION.get());
      boolean scoped = Boolean.TRUE.equals(XM_SCOPE.get());
      XM_DIRECTION.remove();
      XM_STATION.remove();
      XM_SCOPE.remove();

      try {
         if (xiamenDirection != null) {
            this.renderOwnPanel(storedMatrixTransformations, platformId, state, xiamenDirection, false, leftBlocks, rightBlocks, facing, color, light);
            return;
         }

         if (xiamenStation) {
            this.renderStationNamePanel(storedMatrixTransformations, platformId, state, leftBlocks, rightBlocks, facing, color, light);
            return;
         }

         // 线路图段：正面已由 MTR 的 render() 用厦门款 route map 画在 z = 0 上；
         // 这里只补背面的厦门款站名板 + 下沿色带 —— 不调 super。
         if (isContentHalf(state)) {
            this.renderBackStationNameAndStrip(storedMatrixTransformations, platformId, state, leftBlocks, rightBlocks, facing, color, light);
         }
      } finally {
         if (scoped) {
            XiamenRouteScope.pop();
         }
      }
   }

   /** 自绘段（深圳三档 / 厦门方向段）：正面面板 + 背面厦门款站名板 + 下沿色带。 */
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
               // 玻璃：白底；深圳用深圳款，厦门用厦门款站名板。
               texture = shenzhen ? ShenzhenRouteCache.stationPanel(platformId, arrowDirection, aspect, false) : xiamenStationBoard(platformId, aspect);
               break;
            case DIRECTION:
               texture = shenzhen ? ShenzhenRouteCache.directionArrow(platformId, arrowDirection, aspect, false) : ShenzhenRouteCache.xiamenDirectionArrow(platformId, arrowDirection, aspect, false);
            }

            if (texture != null) {
               this.drawPanel(stored, texture, leftBlocks, rightBlocks, facing, color, light, width);
            }

            // 背面（玻璃另一侧）：每一格都画厦门款站名板，与正面是什么段无关。
            this.drawBackStationName(stored, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);
            this.renderColorStrip(stored, platformId, state, facing, color, light);
         }
      }
   }

   /** 厦门「本站站名」段：正面厦门款站名板 + 背面同款 + 下沿色带。 */
   private void renderStationNamePanel(StoredMatrixTransformations stored, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) != EnumSide.SINGLE && platformId != 0L) {
         float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
         float height = 1.0F - this.topPadding - this.bottomPadding;
         if (width > 0.0F && height > 0.0F) {
            float aspect = width / height;
            ResourceLocation panel = xiamenStationBoard(platformId, aspect);
            if (panel != null) {
               this.drawPanel(stored, panel, leftBlocks, rightBlocks, facing, color, light, width, false);
            }

            this.drawBackStationName(stored, platformId, aspect, leftBlocks, rightBlocks, facing, color, light, width);
            this.renderColorStrip(stored, platformId, state, facing, color, light);
         }
      }
   }

   /** 厦门款站名板：先线路数据版，再「只读站名」版，取不到就返回 null（宁可不画，也不调 super）。 */
   private static ResourceLocation xiamenStationBoard(long platformId, float aspect) {
      ResourceLocation panel = ShenzhenRouteCache.xiamenStationPanel(platformId, 0, aspect, false);
      return panel != null ? panel : ShenzhenRouteCache.xiamenStationName(platformId, aspect, false);
   }

   /** 线路图段的背面：MTR 的 render() 只画正面（z = 0），背面这块由我们补（不调 super）。 */
   private void renderBackStationNameAndStrip(StoredMatrixTransformations stored, long platformId, BlockState state, int leftBlocks, int rightBlocks, Direction facing, int color, int light) {
      if (IBlock.getStatePropertySafe(state, SIDE_EXTENDED) != EnumSide.SINGLE) {
         float width = (float)(leftBlocks + rightBlocks + 1) - this.sidePadding * 2.0F;
         float height = 1.0F - this.topPadding - this.bottomPadding;
         if (width > 0.0F && height > 0.0F) {
            this.drawBackStationName(stored, platformId, width / height, leftBlocks, rightBlocks, facing, color, light, width);
            this.renderColorStrip(stored, platformId, state, facing, color, light);
         }
      }
   }

   /**
    * 玻璃背面那一层：每一格都画厦门款站名板（xiamenStationPanel，白底 + 中文大 + 英文小）。
    * z = 0.125，左右切片与 u 一起对调 → 从背面看字是正的；取不到图就跳过（绝不退到 MTR 的单行站名）。
    */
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
