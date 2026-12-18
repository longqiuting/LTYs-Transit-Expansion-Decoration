package dev.js.mtrheadlight.railing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import dev.js.mtrheadlight.client.RenderDistance;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public class RopeFenceRenderer implements BlockEntityRenderer<RopeFenceBlockEntity> {
   private static final ResourceLocation ROPE_FLAT_WHITE = new ResourceLocation("mtrlte", "textures/block/flat_white.png");
   private static final double HALF_HEIGHT = 0.0375D;
   private static final int MAX_ICONS = 512;
   private static RenderType layer;

   public RopeFenceRenderer(Context context) {
   }

   public boolean rendersOutsideBoundingBox(RopeFenceBlockEntity entity) {
      return true;
   }

   public int getViewDistance() {
      return RenderDistance.blocks();
   }

   public boolean isInRenderDistance(RopeFenceBlockEntity entity, Vec3 cameraPos) {
      return RenderDistance.inRange(entity, cameraPos);
   }

   public void render(RopeFenceBlockEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      Level world = entity.getLevel();
      if (world != null) {
         BlockPos self = entity.getBlockPos();
         BlockState selfState = world.getBlockState(self);
         if (selfState.getBlock() instanceof RopeFenceBlock) {
            int selfRotation = RopeFenceBlock.rotationOf(selfState);
            if ((selfRotation & 1) == 1) {
               renderColumn(selfState, selfRotation, matrices, vertexConsumers, light, overlay);
            }

            List<RopeFenceBlockEntity.Link> links = entity.linkEntries();
            if (!links.isEmpty()) {
               long nowMs = System.currentTimeMillis();
               Iterator var14 = links.iterator();

               while(true) {
                  RopeFenceBlockEntity.Link link;
                  BlockPos peer;
                  BlockState peerState;
                  while(true) {
                     if (!var14.hasNext()) {
                        return;
                     }

                     link = (RopeFenceBlockEntity.Link)var14.next();
                     peer = link.pos();
                     if (peer != null && !peer.equals(self) && self.asLong() < peer.asLong()) {
                        peerState = world.getBlockState(peer);
                        if (peerState.getBlock() instanceof RopeFenceBlock) {
                           BlockEntity tint = world.getBlockEntity(peer);
                           if (!(tint instanceof RopeFenceBlockEntity)) {
                              break;
                           }

                           RopeFenceBlockEntity back = (RopeFenceBlockEntity)tint;
                           if (back.hasLink(self)) {
                              break;
                           }
                        }
                     }
                  }

                  RopeConfig cfg = link.config();
                  int tint = cfg.color & 16777215;
                  float tintR = (float)(tint >> 16 & 255) / 255.0F;
                  float tintG = (float)(tint >> 8 & 255) / 255.0F;
                  float tintB = (float)(tint & 255) / 255.0F;
                  VertexConsumer consumer = vertexConsumers.getBuffer(layer());
                  int peerRotation = RopeFenceBlock.rotationOf(peerState);
                  int[] pair = RopeFenceBlock.shortestPair(self, selfRotation, peer, peerRotation);
                  Vec3 from = RopeFenceBlock.connectorPoint(self, selfRotation, pair[0]).subtract((double)self.getX(), (double)self.getY(), (double)self.getZ());
                  Vec3 to = RopeFenceBlock.connectorPoint(peer, peerRotation, pair[1]).subtract((double)self.getX(), (double)self.getY(), (double)self.getZ());
                  double straight = from.distanceTo(to);
                  if (!(straight < 1.0E-4D)) {
                     double sagBlocks = cfg.sag <= 0.0D ? 0.0D : cfg.sag * Math.min(1.0D, straight / 4.0D);
                     RopeFenceRenderer.Curve curve = new RopeFenceRenderer.Curve(from, to, sagBlocks, straight);
                     drawRibbon(matrices, consumer, curve, light, overlay, tintR, tintG, tintB);
                     if (!RopeIconCache.sourceOf(cfg).isEmpty()) {
                        drawIcons(curve, cfg, matrices, vertexConsumers, light, overlay, nowMs);
                     }
                  }
               }
            }
         }
      }
   }

   private static void renderColumn(BlockState state, int rotation, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      BlockState fullModelState = (BlockState)state.setValue(RopeFenceBlock.ROTATION, 0);
      matrices.pushPose();
      matrices.translate(0.5D, 0.0D, 0.5D);
      matrices.mulPose(Axis.YP.rotationDegrees((float)(-rotation) * 45.0F));
      matrices.translate(-0.5D, 0.0D, -0.5D);
      Minecraft.getInstance().getBlockRenderer().renderSingleBlock(fullModelState, matrices, vertexConsumers, light, overlay);
      matrices.popPose();
   }

   private static RenderType layer() {
      if (layer == null) {
         layer = RenderType.entitySolid(ROPE_FLAT_WHITE);
      }

      return layer;
   }

   private static void drawRibbon(PoseStack matrices, VertexConsumer consumer, RopeFenceRenderer.Curve curve, int light, int overlay, float r, float g, float b) {
      double length = curve.length;
      int segments = Math.max(4, Math.min(96, (int)Math.ceil(length * 6.0D)));
      Pose entry = matrices.last();

      for(int i = 0; i < segments; ++i) {
         double t0 = (double)i / (double)segments;
         double t1 = (double)(i + 1) / (double)segments;
         Vec3 up0 = curve.bandUp(t0);
         Vec3 up1 = curve.bandUp(t1);
         Vec3 a = curve.point(t0).subtract(curve.tangent(t0).scale(i == 0 ? 0.0D : 0.002D));
         Vec3 bb = curve.point(t1).add(curve.tangent(t1).scale(i == segments - 1 ? 0.0D : 0.002D));
         Vec3 p0 = a.add(up0.scale(0.0375D));
         Vec3 p1 = a.subtract(up0.scale(0.0375D));
         Vec3 p2 = bb.subtract(up1.scale(0.0375D));
         Vec3 p3 = bb.add(up1.scale(0.0375D));
         Vec3 faceNormal = p1.subtract(p0).cross(p2.subtract(p0));
         if (faceNormal.lengthSqr() < 1.0E-8D) {
            faceNormal = new Vec3(0.0D, 1.0D, 0.0D);
         }

         faceNormal = faceNormal.normalize();
         float nx = (float)faceNormal.x;
         float ny = (float)faceNormal.y;
         float nz = (float)faceNormal.z;
         vertex(consumer, entry, p0, 0.0F, 0.0F, light, overlay, nx, ny, nz, r, g, b);
         vertex(consumer, entry, p1, 0.0F, 1.0F, light, overlay, nx, ny, nz, r, g, b);
         vertex(consumer, entry, p2, 1.0F, 1.0F, light, overlay, nx, ny, nz, r, g, b);
         vertex(consumer, entry, p3, 1.0F, 0.0F, light, overlay, nx, ny, nz, r, g, b);
         vertex(consumer, entry, p3, 1.0F, 0.0F, light, overlay, -nx, -ny, -nz, r, g, b);
         vertex(consumer, entry, p2, 1.0F, 1.0F, light, overlay, -nx, -ny, -nz, r, g, b);
         vertex(consumer, entry, p1, 0.0F, 1.0F, light, overlay, -nx, -ny, -nz, r, g, b);
         vertex(consumer, entry, p0, 0.0F, 0.0F, light, overlay, -nx, -ny, -nz, r, g, b);
      }

   }

   private static void drawIcons(RopeFenceRenderer.Curve curve, RopeConfig cfg, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay, long nowMs) {
      String source = RopeIconCache.sourceOf(cfg);
      if (!source.isEmpty()) {
         ResourceLocation frameId = RopeIconCache.frameOf(source, nowMs);
         if (frameId != null) {
            RenderType iconLayer = RopeIconCache.layer(frameId);
            if (iconLayer != null) {
               double width = Math.max(0.05D, cfg.iconWidth);
               double height = Math.max(0.05D, cfg.iconHeight);
               double gap = Math.max(0.0D, cfg.spacing);
               double pitch = width + gap;
               if (pitch < 0.05D) {
                  pitch = 0.05D;
               }

               double length = curve.length;
               VertexConsumer consumer = vertexConsumers.getBuffer(iconLayer);
               Pose entry = matrices.last();
               double halfH = height * 0.5D;
               int count = 0;

               for(double s = 0.0D; s + width <= length + 1.0E-4D && count < 512; ++count) {
                  double t0 = Math.max(0.0D, Math.min(1.0D, s / length));
                  double t1 = Math.max(0.0D, Math.min(1.0D, (s + width) / length));
                  Vec3 up0 = curve.bandUp(t0);
                  Vec3 up1 = curve.bandUp(t1);
                  Vec3 c0 = curve.point(t0);
                  Vec3 c1 = curve.point(t1);
                  Vec3 p0 = c0.add(up0.scale(halfH));
                  Vec3 p1 = c0.subtract(up0.scale(halfH));
                  Vec3 p2 = c1.subtract(up1.scale(halfH));
                  Vec3 p3 = c1.add(up1.scale(halfH));
                  Vec3 normal = p1.subtract(p0).cross(p2.subtract(p0));
                  if (normal.lengthSqr() < 1.0E-8D) {
                     normal = new Vec3(0.0D, 0.0D, 1.0D);
                  }

                  normal = normal.normalize();
                  Vec3 offset = normal.scale(0.004D);
                  drawIconQuad(consumer, entry, p0.add(offset), p1.add(offset), p2.add(offset), p3.add(offset), light, overlay, normal, false);
                  drawIconQuad(consumer, entry, p0.subtract(offset), p1.subtract(offset), p2.subtract(offset), p3.subtract(offset), light, overlay, normal, true);
                  s += pitch;
               }

            }
         }
      }
   }

   private static void drawIconQuad(VertexConsumer consumer, Pose entry, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int light, int overlay, Vec3 normal, boolean mirrorU) {
      float nx = (float)normal.x;
      float ny = (float)normal.y;
      float nz = (float)normal.z;
      float uLeft = mirrorU ? 1.0F : 0.0F;
      float uRight = mirrorU ? 0.0F : 1.0F;
      vertex(consumer, entry, p0, uLeft, 0.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
      vertex(consumer, entry, p1, uLeft, 1.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
      vertex(consumer, entry, p2, uRight, 1.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
      vertex(consumer, entry, p3, uRight, 0.0F, light, overlay, nx, ny, nz, 1.0F, 1.0F, 1.0F);
   }

   private static void vertex(VertexConsumer consumer, Pose entry, Vec3 pos, float u, float v, int light, int overlay, float nx, float ny, float nz, float r, float g, float b) {
      consumer.vertex(entry.pose(), (float)pos.x, (float)pos.y, (float)pos.z).color(r, g, b, 1.0F).uv(u, v).overlayCoords(overlay).uv2(light).normal(entry.normal(), nx, ny, nz).endVertex();
   }

   private static final class Curve {
      final Vec3 from;
      final Vec3 to;
      final double sag;
      final double length;
      final Vec3 horizontalNormal;

      Curve(Vec3 from, Vec3 to, double sag, double length) {
         this.from = from;
         this.to = to;
         this.sag = sag;
         this.length = length;
         Vec3 h = new Vec3(to.x - from.x, 0.0D, to.z - from.z);
         if (h.lengthSqr() < 1.0E-8D) {
            h = new Vec3(1.0D, 0.0D, 0.0D);
         }

         h = h.normalize();
         Vec3 n = h.cross(new Vec3(0.0D, 1.0D, 0.0D));
         if (n.lengthSqr() < 1.0E-8D) {
            n = new Vec3(1.0D, 0.0D, 0.0D);
         }

         this.horizontalNormal = n.normalize();
      }

      Vec3 point(double t) {
         double c = Math.max(0.0D, Math.min(1.0D, t));
         Vec3 p = this.from.add(this.to.subtract(this.from).scale(c));
         if (this.sag > 0.0D) {
            p = p.add(0.0D, -this.sag * 4.0D * c * (1.0D - c), 0.0D);
         }

         return p;
      }

      Vec3 tangent(double t) {
         double e = 5.0E-4D;
         double a = Math.max(0.0D, t - 5.0E-4D);
         double b = Math.min(1.0D, t + 5.0E-4D);
         Vec3 d = this.point(b).subtract(this.point(a));
         double l = d.length();
         if (l < 1.0E-8D) {
            d = this.to.subtract(this.from);
            double l2 = d.length();
            return l2 < 1.0E-8D ? new Vec3(1.0D, 0.0D, 0.0D) : d.scale(1.0D / l2);
         } else {
            return d.scale(1.0D / l);
         }
      }

      Vec3 bandUp(double t) {
         Vec3 up = this.horizontalNormal.cross(this.tangent(t));
         if (up.lengthSqr() < 1.0E-8D) {
            up = new Vec3(0.0D, 1.0D, 0.0D);
         }

         up = up.normalize();
         if (up.y < 0.0D) {
            up = up.scale(-1.0D);
         }

         return up;
      }
   }
}
