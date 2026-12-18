package dev.js.mtrheadlight.xiamen.dep;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.js.mtrheadlight.client.RenderDistance;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class DepPoleRenderer implements BlockEntityRenderer<DepPoleBlockEntity> {
   public boolean rendersOutsideBoundingBox(DepPoleBlockEntity entity) {
      return true;
   }

   public int getViewDistance() {
      return RenderDistance.blocks();
   }

   public boolean isInRenderDistance(DepPoleBlockEntity entity, Vec3 cameraPos) {
      return RenderDistance.inRange(entity, cameraPos);
   }

   public DepPoleRenderer(Context context) {
   }

   public void render(DepPoleBlockEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      Level world = entity.getLevel();
      BlockState state = world != null ? world.getBlockState(entity.getBlockPos()) : entity.getBlockState();
      if (state.getBlock() instanceof DepPoleBlock) {
         RawMesh mesh = RawModelJson.get(RawModelJson.id("dep_pole"));
         if (mesh != null) {
            RenderType layer = RawModelRenderer.cutoutLayer(mesh);
            VertexConsumer consumer = vertexConsumers.getBuffer(layer);
            Direction facing = state.hasProperty(DepPoleBlock.FACING) ? (Direction)state.getValue(DepPoleBlock.FACING) : Direction.NORTH;
            int degrees = DepPoleBlock.blockRotation(facing);
            Direction depFacing = findDepBelow(world, entity.getBlockPos());
            matrices.pushPose();

            try {
               if (depFacing != null) {
                  double pivotX = 0.5D;
                  double pivotZ = 0.446875D;
                  matrices.translate(0.5D, 0.0D, 0.5D);
                  matrices.mulPose(Axis.YN.rotationDegrees((float)DepOnRoofBlock.blockRotation(depFacing)));
                  matrices.translate(-0.5D, 0.0D, -0.5D);
                  matrices.translate(0.5D, 0.0D, 0.446875D);
                  matrices.mulPose(Axis.YP.rotationDegrees(90.0F));
                  matrices.translate(-0.5D, 0.0D, -0.446875D);
               } else if (degrees != 0) {
                  matrices.translate(0.5F, 0.0F, 0.5F);
                  matrices.mulPose(Axis.YN.rotationDegrees((float)degrees));
                  matrices.translate(-0.5F, 0.0F, -0.5F);
               }

               RawModelRenderer.render(matrices, consumer, mesh, light, overlay);
            } finally {
               matrices.popPose();
            }

         }
      }
   }

   private static Direction findDepBelow(Level world, BlockPos pos) {
      BlockPos below = pos.below();

      for(int i = 0; i < 32; ++i) {
         BlockState belowState = world.getBlockState(below);
         if (belowState.getBlock() instanceof DepOnRoofBlock) {
            return (Direction)belowState.getOptionalValue(HorizontalDirectionalBlock.FACING).orElse(Direction.NORTH);
         }

         if (!(belowState.getBlock() instanceof DepPoleBlock)) {
            break;
         }

         below = below.below();
      }

      return null;
   }
}
