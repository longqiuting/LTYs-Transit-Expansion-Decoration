package dev.js.mtrheadlight.pole;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

public final class PoleRawRenderer implements BlockEntityRenderer<AmtrPoleBottomBlockEntity> {
   private static final float Y_BOTTOM = 0.17F;
   private static final float Y_TOP = 0.23F;
   private static final float OUT = 1.056875F;
   private static final float OUT_NEG = -0.056875F;

   public PoleRawRenderer(Context context) {
   }

   public void render(AmtrPoleBottomBlockEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      if (entity.getLevel() != null) {
         try {
            int rgb = entity.cacheOnlyColor() & 16777215;
            if (rgb == 16777215) {
               int resolved = PoleColors.resolve(entity.getLevel(), entity.getBlockPos());
               if (resolved != 0) {
                  rgb = resolved & 16777215;
               }
            }

            float r = (float)(rgb >> 16 & 255) / 255.0F;
            float g = (float)(rgb >> 8 & 255) / 255.0F;
            float b = (float)(rgb & 255) / 255.0F;
            VertexConsumer buffer = vertexConsumers.getBuffer(RenderType.solid());
            Pose entry = matrices.last();
            float y0 = 0.17F;
            float y1 = 0.23F;
            float p = 1.056875F;
            float n = -0.056875F;
            quad(entry, buffer, entity, r, g, b, 0.0F, 0.0F, -1.0F, new float[]{0.0F, 0.17F, -0.056875F}, new float[]{1.0F, 0.17F, -0.056875F}, new float[]{1.0F, 0.23F, -0.056875F}, new float[]{0.0F, 0.23F, -0.056875F});
            quad(entry, buffer, entity, r, g, b, 0.0F, 0.0F, 1.0F, new float[]{1.0F, 0.17F, 1.056875F}, new float[]{0.0F, 0.17F, 1.056875F}, new float[]{0.0F, 0.23F, 1.056875F}, new float[]{1.0F, 0.23F, 1.056875F});
            quad(entry, buffer, entity, r, g, b, -1.0F, 0.0F, 0.0F, new float[]{-0.056875F, 0.17F, 0.0F}, new float[]{-0.056875F, 0.17F, 1.0F}, new float[]{-0.056875F, 0.23F, 1.0F}, new float[]{-0.056875F, 0.23F, 0.0F});
            quad(entry, buffer, entity, r, g, b, 1.0F, 0.0F, 0.0F, new float[]{1.056875F, 0.17F, 1.0F}, new float[]{1.056875F, 0.17F, 0.0F}, new float[]{1.056875F, 0.23F, 0.0F}, new float[]{1.056875F, 0.23F, 1.0F});
            float dg = (float)(1.0D / Math.sqrt(2.0D));
            quad(entry, buffer, entity, r, g, b, dg, 0.0F, dg, new float[]{1.0F, 0.17F, 1.056875F}, new float[]{1.056875F, 0.17F, 1.0F}, new float[]{1.056875F, 0.23F, 1.0F}, new float[]{1.0F, 0.23F, 1.056875F});
            quad(entry, buffer, entity, r, g, b, dg, 0.0F, -dg, new float[]{1.056875F, 0.17F, 0.0F}, new float[]{1.0F, 0.17F, -0.056875F}, new float[]{1.0F, 0.23F, -0.056875F}, new float[]{1.056875F, 0.23F, 0.0F});
            quad(entry, buffer, entity, r, g, b, -dg, 0.0F, -dg, new float[]{-0.056875F, 0.17F, 0.0F}, new float[]{0.0F, 0.17F, -0.056875F}, new float[]{0.0F, 0.23F, -0.056875F}, new float[]{-0.056875F, 0.23F, 0.0F});
            quad(entry, buffer, entity, r, g, b, -dg, 0.0F, dg, new float[]{0.0F, 0.17F, 1.056875F}, new float[]{-0.056875F, 0.17F, 1.0F}, new float[]{-0.056875F, 0.23F, 1.0F}, new float[]{0.0F, 0.23F, 1.056875F});
         } catch (Throwable var18) {
            LteLog.LOGGER.warn("[lte] pole band render skipped", var18);
         }

      }
   }

   private static void quad(Pose entry, VertexConsumer buffer, AmtrPoleBottomBlockEntity entity, float cr, float cg, float cb, float nx, float ny, float nz, float[] a, float[] b, float[] c, float[] d) {
      Direction facing = dominant(nx, ny, nz);
      int light = lightOf(entity, facing);
      float[] e1 = new float[]{b[0] - a[0], b[1] - a[1], b[2] - a[2]};
      float[] e2 = new float[]{d[0] - a[0], d[1] - a[1], d[2] - a[2]};
      float cx = e1[1] * e2[2] - e1[2] * e2[1];
      float cy = e1[2] * e2[0] - e1[0] * e2[2];
      float cz = e1[0] * e2[1] - e1[1] * e2[0];
      boolean flip = cx * nx + cy * ny + cz * nz < 0.0F;
      vertex(entry, buffer, a, cr, cg, cb, light, nx, ny, nz);
      vertex(entry, buffer, flip ? d : b, cr, cg, cb, light, nx, ny, nz);
      vertex(entry, buffer, c, cr, cg, cb, light, nx, ny, nz);
      vertex(entry, buffer, flip ? b : d, cr, cg, cb, light, nx, ny, nz);
   }

   private static void vertex(Pose entry, VertexConsumer buffer, float[] pos, float cr, float cg, float cb, int light, float nx, float ny, float nz) {
      buffer.vertex(entry.pose(), pos[0], pos[1], pos[2]).color(cr, cg, cb, 1.0F).uv(0.0F, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(entry.normal(), nx, ny, nz).endVertex();
   }

   private static Direction dominant(float nx, float ny, float nz) {
      if (Math.abs(nx) >= Math.abs(nz)) {
         return nx >= 0.0F ? Direction.EAST : Direction.WEST;
      } else {
         return nz >= 0.0F ? Direction.SOUTH : Direction.NORTH;
      }
   }

   private static int lightOf(AmtrPoleBottomBlockEntity entity, Direction facing) {
      BlockPos base = entity.getBlockPos();
      int light = LevelRenderer.getLightColor(entity.getLevel(), base.relative(facing));
      if (light == 0) {
         light = LevelRenderer.getLightColor(entity.getLevel(), base);
      }

      return light == 0 ? 15728880 : light;
   }
}
