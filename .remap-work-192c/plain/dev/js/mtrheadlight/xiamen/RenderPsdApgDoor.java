package dev.js.mtrheadlight.xiamen;

import com.mojang.blaze3d.vertex.PoseStack;
import mtr.block.BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase;
import mtr.render.RenderPSDAPGDoor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;

public class RenderPsdApgDoor extends RenderPSDAPGDoor<TileEntityPSDAPGDoorBase> implements IXiamenTextureNamespace {
   private static final int TYPE = 2;

   public boolean rendersOutsideBoundingBox(TileEntityPSDAPGDoorBase entity) {
      return true;
   }

   public RenderPsdApgDoor(Context context) {
      super(context.getBlockEntityRenderDispatcher(), 2);
   }

   public String lte$textureNamespace() {
      return "mtrlte";
   }

   public void render(TileEntityPSDAPGDoorBase entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      String variant = XiamenObjects.textureVariantOf(entity.getBlockState().getBlock());
      String lightColor = XiamenDoorLights.colorFor(entity.getBlockState().getBlock());
      XiamenTextures.withVariant(variant, lightColor, () -> this.drawInMtr(entity, tickDelta, matrices, vertexConsumers, light, overlay));
   }

   private void drawInMtr(TileEntityPSDAPGDoorBase entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      super.render(entity, tickDelta, matrices, vertexConsumers, light, overlay);
   }
}
