package dev.js.mtrheadlight.xiamen;

import com.mojang.blaze3d.vertex.PoseStack;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.render.RenderPSDAPGDoor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public class RenderPsdDoor extends RenderPSDAPGDoor<BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase> implements IXiamenTextureNamespace {
   private static final int TYPE = 0;

   public boolean rendersOutsideBoundingBox(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity) {
      return true;
   }

   public RenderPsdDoor(BlockEntityRendererProvider.Context context) {
      super(context.getBlockEntityRenderDispatcher(), 0);
   }

   public String lte$textureNamespace() {
      return "mtrlte";
   }

   public void render(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      String variant = XiamenObjects.textureVariantOf(entity.getBlockState().getBlock());
      String lightColor = XiamenDoorLights.colorFor(entity.getBlockState().getBlock());
      XiamenTextures.withVariant(variant, lightColor, () -> this.drawInMtr(entity, tickDelta, matrices, vertexConsumers, light, overlay));
   }

   private void drawInMtr(BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      super.render(entity, tickDelta, matrices, vertexConsumers, light, overlay);
   }
}
