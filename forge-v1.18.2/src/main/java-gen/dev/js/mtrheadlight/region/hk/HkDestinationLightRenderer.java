package dev.js.mtrheadlight.region.hk;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Vector3f;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class HkDestinationLightRenderer implements BlockEntityRenderer<HkDestinationLightBlockEntity> {
   private static final float OUTSET_PX = 0.02F;
   private static final float FADE_IN_SECONDS = 0.45F;
   private static final float FADE_OUT_SECONDS = 0.8F;
   private static final int LIMIT = 2048;
   private static final Map<Long, HkDestinationLightRenderer.Fade> FADES = new ConcurrentHashMap();
   private static final Map<ResourceLocation, RenderType> TRANSLUCENT = new ConcurrentHashMap();

   public void render(HkDestinationLightBlockEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      if (entity.getLevel() != null) {
         long key = entity.getBlockPos().asLong();
         int target = DestinationColors.colorAt(entity.getLevel(), entity.getBlockPos());
         float alpha = advance(key, target);
         boolean full = entity.getBlockState().getBlock() instanceof HkDestinationLightFullBlock;
         RawMesh mesh = RawModelJson.get(RawModelJson.id(full ? "hk_destination_light_full" : "hk_destination_light"));
         if (mesh != null) {
            matrices.pushPose();
            matrices.translate(0.5D, 0.0D, 0.5D);
            matrices.mulPose(Vector3f.YP.rotationDegrees(-yaw(entity.getBlockState())));
            matrices.translate(-0.5D, 0.0D, -0.5D);
            VertexConsumer consumer = vertexConsumers.getBuffer((RenderType)TRANSLUCENT.computeIfAbsent(mesh.texture(), RenderType::entityCutout));
            int rgb = FADES.get(key) == null ? target : ((HkDestinationLightRenderer.Fade)FADES.get(key)).rgb;
            float r = 1.0F - alpha + (float)(rgb >> 16 & 255) / 255.0F * alpha;
            float g = 1.0F - alpha + (float)(rgb >> 8 & 255) / 255.0F * alpha;
            float b = 1.0F - alpha + (float)(rgb & 255) / 255.0F * alpha;
            RawModelRenderer.render(matrices, consumer, mesh, 15728880, OverlayTexture.NO_OVERLAY, true, r, g, b, 1.0F, 0.0F);
            matrices.popPose();
         }
      }
   }

   private static float advance(long key, int target) {
      long now = System.currentTimeMillis();
      HkDestinationLightRenderer.Fade fade = (HkDestinationLightRenderer.Fade)FADES.computeIfAbsent(key, (k) -> {
         HkDestinationLightRenderer.Fade created = new HkDestinationLightRenderer.Fade();
         created.lastMs = now;
         return created;
      });
      float dt = Math.min(0.25F, Math.max(0.0F, (float)(now - fade.lastMs) / 1000.0F));
      fade.lastMs = now;
      if (target != 0) {
         fade.rgb = target;
         fade.alpha = Math.min(1.0F, fade.alpha + dt / 0.45F);
      } else {
         fade.alpha = Math.max(0.0F, fade.alpha - dt / 0.8F);
      }

      if (FADES.size() > 2048) {
         FADES.clear();
      }

      return fade.alpha;
   }

   public static void clear() {
      FADES.clear();
   }

   private static float yaw(BlockState state) {
      if (!state.hasProperty(HkDestinationLightBlock.FACING)) {
         return 0.0F;
      } else {
         Direction facing = (Direction)state.getValue(HkDestinationLightBlock.FACING);
         float var10000;
         switch (facing) {
            case EAST:
               var10000 = 90.0F;
               break;
            case SOUTH:
               var10000 = 180.0F;
               break;
            case WEST:
               var10000 = 270.0F;
               break;
            default:
               var10000 = 0.0F;
         }

         return var10000;
      }
   }

   public int getViewDistance() {
      return 128;
   }

   public boolean isInRenderDistance(HkDestinationLightBlockEntity entity, Vec3 cameraPos) {
      return entity.getBlockPos().closerToCenterThan(cameraPos, 128.0D);
   }

   private static final class Fade {
      private float alpha;
      private int rgb;
      private long lastMs;
   }
}
