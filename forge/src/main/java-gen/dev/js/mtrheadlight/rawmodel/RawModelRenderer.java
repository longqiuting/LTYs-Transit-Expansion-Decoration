package dev.js.mtrheadlight.rawmodel;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

public final class RawModelRenderer {
   private static final Map<ResourceLocation, RenderType> CUTOUT_LAYERS = new ConcurrentHashMap();
   private static final Map<ResourceLocation, RenderType> SOLID_LAYERS = new ConcurrentHashMap();

   private RawModelRenderer() {
   }

   public static RenderType cutoutLayer(RawMesh mesh) {
      return (RenderType)CUTOUT_LAYERS.computeIfAbsent(mesh.texture(), RenderType::entityCutout);
   }

   public static RenderType solidLayer(RawMesh mesh) {
      return (RenderType)SOLID_LAYERS.computeIfAbsent(mesh.texture(), RenderType::entitySolid);
   }

   public static void render(PoseStack matrices, VertexConsumer consumer, RawMesh mesh, int light, int overlay) {
      render(matrices, consumer, mesh, light, overlay, false);
   }

   public static void render(PoseStack matrices, VertexConsumer consumer, RawMesh mesh, int light, int overlay, boolean emissive) {
      render(matrices, consumer, mesh, light, overlay, emissive, 1.0F, 1.0F, 1.0F);
   }

   public static void render(PoseStack matrices, VertexConsumer consumer, RawMesh mesh, int light, int overlay, boolean emissive, float red, float green, float blue) {
     render(matrices, consumer, mesh, light, overlay, emissive, red, green, blue, 1.0F);
   }

   /** 同 9 参版本，但整份网格乘一个 <b>alpha</b>（渐变亮起 / 熄灭用，配合半透明图层）。 */
   public static void render(PoseStack matrices, VertexConsumer consumer, RawMesh mesh, int light, int overlay, boolean emissive, float red, float green, float blue, float alpha) {
     render(matrices, consumer, mesh, light, overlay, emissive, red, green, blue, alpha, 0.0F);
   }

   /**
   * 再加一个「沿面法线外扩」：{@code inflate} 以 1/16 格为单位，把每个顶点沿它所在面的法线推开
   * （发光层压在方块表面之上时用；只放大整份网格对薄几何几乎没用）。
   */
   public static void render(PoseStack matrices, VertexConsumer consumer, RawMesh mesh, int light, int overlay, boolean emissive, float red, float green, float blue, float alpha, float inflate) {
     if (mesh != null && consumer != null) {
        PoseStack.Pose entry = matrices.last();

        for(RawMesh.Quad quad : mesh.quads()) {
           boolean bright = emissive || quad.fullBright();
           int quadLight = bright ? 15728880 : light;
           float shade = bright ? 1.0F : quad.shade();
           float[][] pos = quad.pos();
           float[][] uv = quad.uv();
           float[] n = quad.normal();

           for(int i = 0; i < 4; ++i) {
              consumer.vertex(entry.pose(), (pos[i][0] + n[0] * inflate) / 16.0F, (pos[i][1] + n[1] * inflate) / 16.0F, (pos[i][2] + n[2] * inflate) / 16.0F).color(shade * red, shade * green, shade * blue, alpha).uv(uv[i][0], uv[i][1]).overlayCoords(overlay).uv2(quadLight).normal(entry.normal(), n[0], n[1], n[2]).endVertex();
           }
        }

     }
   }
   }
