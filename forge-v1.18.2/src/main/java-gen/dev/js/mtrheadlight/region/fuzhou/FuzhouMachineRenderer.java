package dev.js.mtrheadlight.region.fuzhou;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.pole.PoleColors;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class FuzhouMachineRenderer implements BlockEntityRenderer<FuzhouMachineBlockEntity> {
   private static final String OFF_TEXTURE = "textures/block/fuzhou_ticket_machine_off";
   private static final float SCROLL_SPEED = 2.4E-4F;
   private static final float SCROLL_GAP = 0.1F;
   private static final ResourceLocation FLAT_WHITE = new ResourceLocation("mtrlte", "textures/block/flat_white.png");

   public FuzhouMachineRenderer(BlockEntityRendererProvider.Context context) {
   }

   public void render(FuzhouMachineBlockEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      Level world = entity.getLevel();
      if (world != null) {
         Block config = entity.getBlockState().getBlock();
         if (config instanceof FuzhouMachineBlock) {
            FuzhouMachineBlock block = (FuzhouMachineBlock)config;
            FuzhouMachineBlockEntity var15 = configOf(entity);
            boolean upper = FuzhouMachineBlock.isUpper(entity.getBlockState());

            try {
               matrices.pushPose();
               matrices.translate(0.5D, 0.0D, 0.5D);
               matrices.mulPose(Vector3f.YP.rotationDegrees(rotationOf((Direction)entity.getBlockState().getValue(FuzhouMachineBlock.FACING))));
               matrices.translate(-0.5D, 0.0D, -0.5D);
               boolean off = var15.mode() == 2;
               RawMesh body = RawModelJson.get(RawModelJson.id(block.rawModel(entity.getBlockState())));
               if (body != null) {
                  VertexConsumer consumer = vertexConsumers.getBuffer(off ? cutoutLayerOf("textures/block/fuzhou_ticket_machine_off") : RawModelRenderer.cutoutLayer(body));
                  RawModelRenderer.render(matrices, consumer, body, light, OverlayTexture.NO_OVERLAY);
               }

               if (!off) {
                  int rgb = resolveColor(var15);
                  drawFlat(matrices, vertexConsumers, RawModelJson.get(RawModelJson.id(block.colorModel(entity.getBlockState()))), light, (float)(rgb >> 16 & 255) / 255.0F, (float)(rgb >> 8 & 255) / 255.0F, (float)(rgb & 255) / 255.0F);
               }

               if (!off && upper) {
                  drawLed(matrices, vertexConsumers, var15);
               }

               matrices.popPose();
            } catch (Throwable var14) {
               LteLog.LOGGER.warn("[lte] fuzhou machine render skipped", var14);
            }

            return;
         }
      }

   }

   private static FuzhouMachineBlockEntity configOf(FuzhouMachineBlockEntity entity) {
      if (!FuzhouMachineBlock.isUpper(entity.getBlockState()) && entity.getLevel() != null) {
         BlockEntity up = entity.getLevel().getBlockEntity(entity.getBlockPos().above());
         FuzhouMachineBlockEntity var10000;
         if (up instanceof FuzhouMachineBlockEntity) {
            FuzhouMachineBlockEntity upper = (FuzhouMachineBlockEntity)up;
            var10000 = upper;
         } else {
            var10000 = entity;
         }

         return var10000;
      } else {
         return entity;
      }
   }

   private static int resolveColor(FuzhouMachineBlockEntity entity) {
      int var10000;
      switch (entity.colorSource()) {
         case 1:
            int chosen = entity.lineColor() & 16777215;
            if (chosen != 0) {
               var10000 = chosen;
            } else {
               int rgb = PoleColors.resolveLine(entity.getLevel(), entity.getBlockPos());
               var10000 = rgb == 0 ? 16777215 : rgb;
            }
            break;
         case 2:
            var10000 = entity.customColor();
            break;
         default:
            int rgb = PoleColors.resolve(entity.getLevel(), entity.getBlockPos());
            var10000 = rgb == 0 ? 16777215 : rgb;
      }

      return var10000;
   }

   private static void drawLed(PoseStack matrices, MultiBufferSource vertexConsumers, FuzhouMachineBlockEntity config) {
      FuzhouLedTextures.Entry led = FuzhouLedTextures.get(config.ledText());
      if (led != null) {
         VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entityCutout(led.id));
         PoseStack.Pose entry = matrices.last();
         float x1 = 0.0625F;
         float x2 = 0.9375F;
         float y0 = 0.8125F;
         float y1 = 0.9375F;
         float z = 0.6145F;
         float screenAspect = 7.0F;
         float span = Math.min(1.0F, 7.0F / led.aspect);
         if (!config.ledScroll()) {
            float u0 = (1.0F - span) * 0.5F;
            ledQuad(entry, consumer, 0.0625F, 0.9375F, 0.8125F, 0.9375F, 0.6145F, u0, u0 + span);
         } else {
            long time = System.currentTimeMillis() % 3600000L;
            float cycle = span + 1.0F + 0.1F;
            float travelled = (float)time * 2.4E-4F % cycle;
            float left = 1.0F - travelled;
            float visibleStart = Math.max(0.0F, left);
            float visibleEnd = Math.min(1.0F, left + span);
            if (!(visibleEnd <= visibleStart)) {
               float xa = 0.0625F + 0.875F * visibleStart;
               float xb = 0.0625F + 0.875F * visibleEnd;
               float ua = (visibleStart - left) / span;
               float ub = (visibleEnd - left) / span;
               ledQuad(entry, consumer, xa, xb, 0.8125F, 0.9375F, 0.6145F, ua, ub);
            }
         }
      }
   }

   private static void ledQuad(PoseStack.Pose entry, VertexConsumer consumer, float x1, float x2, float y0, float y1, float z, float u0, float u1) {
      int light = 15728880;
      consumer.vertex(entry.pose(), x1, y0, z).color(255, 255, 255, 255).uv(u0, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
      consumer.vertex(entry.pose(), x2, y0, z).color(255, 255, 255, 255).uv(u1, 1.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, -1.0F).endVertex();
      consumer.vertex(entry.pose(), x2, y1, z).color(255, 255, 255, 255).uv(u1, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, -1.0F).endVertex();
      consumer.vertex(entry.pose(), x1, y1, z).color(255, 255, 255, 255).uv(u0, 0.0F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, -1.0F).endVertex();
   }

   private static void drawFlat(PoseStack matrices, MultiBufferSource vertexConsumers, RawMesh mesh, int light, float r, float g, float b) {
      if (mesh != null) {
         VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entitySolid(FLAT_WHITE));
         PoseStack.Pose entry = matrices.last();

         for(RawMesh.Quad quad : mesh.quads()) {
            float shade = quad.fullBright() ? 1.0F : quad.shade();
            float[][] pos = quad.pos();
            float[] n = quad.normal();

            for(int i = 0; i < 4; ++i) {
               consumer.vertex(entry.pose(), pos[i][0] / 16.0F, pos[i][1] / 16.0F, pos[i][2] / 16.0F).color(shade * r, shade * g, shade * b, 1.0F).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(entry.normal(), n[0], n[1], n[2]).endVertex();
            }
         }

      }
   }

   private static float rotationOf(Direction facing) {
      float var10000;
      switch (facing) {
         case NORTH:
            var10000 = 180.0F;
            break;
         case EAST:
            var10000 = 270.0F;
            break;
         case WEST:
            var10000 = 90.0F;
            break;
         default:
            var10000 = 0.0F;
      }

      return var10000;
   }

   private static RenderType cutoutLayerOf(String texture) {
      return RenderType.entityCutoutNoCull(new ResourceLocation("mtrlte", texture + ".png"));
   }
}
