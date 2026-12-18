package dev.js.mtrheadlight.region.fuzhou;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.ScreenSentences;
import dev.js.mtrheadlight.pole.PoleColors;
import dev.js.mtrheadlight.rawmodel.RawMesh;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.rawmodel.RawModelRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context;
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

   public FuzhouMachineRenderer(Context context) {
   }

   public void render(FuzhouMachineBlockEntity entity, float tickDelta, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
      Level world = entity.getLevel();
      if (world != null) {
         Block config = entity.getBlockState().getBlock();
         if (config instanceof FuzhouMachineBlock) {
            FuzhouMachineBlock block = (FuzhouMachineBlock)config;
            FuzhouMachineBlockEntity var16 = configOf(entity);
            MachineConfig forced = DashboardCache.get().forcedTicketConfig(1, var16.machineConfigured());
            boolean upper = FuzhouMachineBlock.isUpper(entity.getBlockState());

            try {
               matrices.pushPose();
               matrices.translate(0.5D, 0.0D, 0.5D);
               matrices.mulPose(Axis.YP.rotationDegrees(rotationOf((Direction)entity.getBlockState().getValue(FuzhouMachineBlock.FACING))));
               matrices.translate(-0.5D, 0.0D, -0.5D);
               boolean off = var16.mode() == 2;
               RawMesh body = RawModelJson.get(RawModelJson.id(block.rawModel(entity.getBlockState())));
               if (body != null) {
                  VertexConsumer consumer = vertexConsumers.getBuffer(off ? cutoutLayerOf("textures/block/fuzhou_ticket_machine_off") : RawModelRenderer.cutoutLayer(body));
                  RawModelRenderer.render(matrices, consumer, body, light, OverlayTexture.NO_OVERLAY);
               }

               if (!off) {
                  int rgb = resolveColor(var16, forced);
                  drawFlat(matrices, vertexConsumers, RawModelJson.get(RawModelJson.id(block.colorModel(entity.getBlockState()))), light, (float)(rgb >> 16 & 255) / 255.0F, (float)(rgb >> 8 & 255) / 255.0F, (float)(rgb & 255) / 255.0F);
               }

               if (!off && upper) {
                  drawLed(matrices, vertexConsumers, var16, forced);
               }

               matrices.popPose();
            } catch (Throwable var15) {
               LteLog.LOGGER.warn("[lte] fuzhou machine render skipped", var15);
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

   private static int resolveColor(FuzhouMachineBlockEntity entity, MachineConfig forced) {
      int source = forced != null ? forced.colorSource() : entity.colorSource();
      int var10000;
      switch(source) {
      case 1:
         int chosen = (forced != null ? forced.line() : entity.lineColor()) & 16777215;
         if (chosen != 0) {
            var10000 = chosen;
         } else {
            int rgb = PoleColors.resolveLine(entity.getLevel(), entity.getBlockPos());
            var10000 = rgb == 0 ? 16777215 : rgb;
         }
         break;
      case 2:
         var10000 = forced != null ? forced.custom() : entity.customColor();
         break;
      default:
         int chosenStation = (forced != null ? forced.stationColor() : entity.stationColor()) & 16777215;
         if (chosenStation != 0) {
            var10000 = chosenStation;
         } else {
            int rgb = PoleColors.resolve(entity.getLevel(), entity.getBlockPos());
            var10000 = rgb == 0 ? 16777215 : rgb;
         }
      }

      return var10000;
   }

   private static void drawLed(PoseStack matrices, MultiBufferSource vertexConsumers, FuzhouMachineBlockEntity config, MachineConfig forced) {
      String rawText = forced != null && forced.text() != null && !forced.text().isBlank() ? forced.text() : config.ledText();
      int ledAlign = forced != null ? forced.align() : config.ledAlign();
      int ledFitMode = forced != null ? forced.fitMode() : config.ledFitMode();
      int ledTextColor = forced != null ? forced.textColor() : config.ledTextColor();
      int ledDisplayMode = forced != null ? forced.displayMode() : config.ledDisplayMode();
      List<String> sentences = ScreenSentences.parse(rawText);
      if (!sentences.isEmpty()) {
         Pose entry = matrices.last();
         float x1 = 0.0625F;
         float x2 = 0.9375F;
         float rawY0 = 0.8125F;
         float rawY1 = 0.9375F;
         float inset = 0.015F;
         float y0 = 0.8275F;
         float y1 = 0.9225F;
         float z = 0.6145F;
         float screenAspect = 9.210524F;
         long now = System.currentTimeMillis();
         if (ledDisplayMode != 1) {
            int count = sentences.size();
            String sentence = (String)sentences.get(ScreenSentences.fixedIndex(count, now));
            boolean fancy = ledDisplayMode == 2 && count > 1;
            float alpha = 1.0F;
            float visible = 1.0F;
            if (fancy) {
               long elapsed = ScreenSentences.fixedElapsed(now);
               alpha = ScreenSentences.fancyAlpha(elapsed);
               visible = ScreenSentences.fancyVisibleTop(elapsed, 1800L);
               if (alpha <= 0.0F || visible <= 0.0F) {
                  return;
               }
            }

            boolean scale = ledFitMode == 1;
            boolean overflow = ledFitMode == 2;
            FuzhouLedTextures.Entry led = !scale && !overflow ? FuzhouLedTextures.getFitted(sentence, 9.210524F, ledTextColor) : FuzhouLedTextures.get(sentence, ledTextColor);
            if (led != null) {
               float wf = led.aspect / 9.210524F;
               float hf = 1.0F;
               if (scale) {
                  if (wf > 1.0F) {
                     hf = 1.0F / wf;
                     wf = 1.0F;
                  }
               } else if (!overflow) {
                  wf = Math.min(1.0F, wf);
               }

               float var10000;
               switch(ledAlign) {
               case 0:
                  var10000 = 0.0F;
                  break;
               case 2:
                  var10000 = 1.0F - wf;
                  break;
               default:
                  var10000 = (1.0F - wf) * 0.5F;
               }

               float offset = var10000;
               float xa = 0.0625F + 0.875F * offset;
               float xb = xa + 0.875F * wf;
               float h = 0.09500003F * hf;
               float yc = 0.875F;
               float ya = 0.875F - h * 0.5F;
               float yb = ya + h;
               float rawW = xb - xa;
               float visA = Math.max(xa, 0.0625F);
               float visB = Math.min(xb, 0.9375F);
               if (!(rawW <= 0.0F) && !(visB <= visA)) {
                  float u0 = (visA - xa) / rawW;
                  float u1 = (visB - xa) / rawW;
                  RenderType layer = RenderType.entityTranslucent(led.id);
                  VertexConsumer consumer = vertexConsumers.getBuffer(layer);
                  if (fancy && visible < 1.0F) {
                     double a = Math.toRadians(22.5D);
                     float nx = (float)(-Math.sin(a));
                     float ny = (float)Math.cos(a);
                     float min = Float.MAX_VALUE;
                     float max = -Float.MAX_VALUE;

                     for(float[] p : new float[][]{{0.0625F, 0.8125F}, {0.9375F, 0.8125F}, {0.0625F, 0.9375F}, {0.9375F, 0.9375F}}) {
                        float proj = nx * p[0] + ny * p[1];
                        min = Math.min(min, proj);
                        max = Math.max(max, proj);
                     }

                     float progress = 1.0F - visible;
                     float threshold = min - 1.0F + (max - min + 2.0F) * progress;
                     texturedQuadWipe(entry, consumer, visA, visB, ya, yb, 0.6145F, u0, u1, nx, ny, threshold, alpha);
                  } else {
                     texturedQuad(entry, consumer, visA, visB, ya, yb, 0.6145F, u0, u1, 1.0F, 0.0F, alpha);
                  }

               }
            }
         } else {
            List<FuzhouLedTextures.Entry> entries = new ArrayList();
            List<Float> spans = new ArrayList();
            List<Long> durations = new ArrayList();
            long totalMs = 0L;

            for(String sentence : sentences) {
               FuzhouLedTextures.Entry led = FuzhouLedTextures.get(sentence, ledTextColor);
               if (led != null) {
                  float span = led.aspect / 9.210524F;
                  float cycle = span + 1.0F + 0.1F;
                  long duration = Math.max(1L, (long)Math.round(cycle / 2.4E-4F));
                  entries.add(led);
                  spans.add(span);
                  durations.add(duration);
                  totalMs += duration;
               }
            }

            if (!entries.isEmpty() && totalMs > 0L) {
               long t = now % totalMs;

               int index;
               for(index = 0; index < entries.size() - 1 && t >= durations.get(index); ++index) {
                  t -= durations.get(index);
               }

               FuzhouLedTextures.Entry led = (FuzhouLedTextures.Entry)entries.get(index);
               float span = spans.get(index);
               float cycle = span + 1.0F + 0.1F;
               float travelled = (float)t * 2.4E-4F % cycle;
               float left = 1.0F - travelled;
               float visibleStart = Math.max(0.0F, left);
               float visibleEnd = Math.min(1.0F, left + span);
               if (!(visibleEnd <= visibleStart)) {
                  VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entityTranslucent(led.id));
                  float xa = 0.0625F + 0.875F * visibleStart;
                  float xb = 0.0625F + 0.875F * visibleEnd;
                  float ua = (visibleStart - left) / span;
                  float ub = (visibleEnd - left) / span;
                  texturedQuad(entry, consumer, xa, xb, 0.8275F, 0.9225F, 0.6145F, ua, ub, 1.0F, 0.0F, 1.0F);
               }
            }
         }
      }
   }

   private static void texturedQuadWipe(Pose entry, VertexConsumer consumer, float x1, float x2, float y0, float y1, float z, float u0, float u1, float nx, float ny, float threshold, float alpha) {
      float[] px = new float[]{x1, x2, x2, x1};
      float[] py = new float[]{y0, y0, y1, y1};
      float[] pu = new float[]{u0, u1, u1, u0};
      float[] pv = new float[]{1.0F, 1.0F, 0.0F, 0.0F};
      float[] qx = new float[8];
      float[] qy = new float[8];
      float[] qu = new float[8];
      float[] qv = new float[8];
      int m = 0;

      for(int i = 0; i < 4; ++i) {
         int prev = (i + 3) % 4;
         float fPrev = nx * px[prev] + ny * py[prev] - threshold;
         float fCur = nx * px[i] + ny * py[i] - threshold;
         boolean inPrev = fPrev >= 0.0F;
         boolean inCur = fCur >= 0.0F;
         if (inPrev != inCur) {
            float t = fPrev / (fPrev - fCur);
            qx[m] = px[prev] + (px[i] - px[prev]) * t;
            qy[m] = py[prev] + (py[i] - py[prev]) * t;
            qu[m] = pu[prev] + (pu[i] - pu[prev]) * t;
            qv[m] = pv[prev] + (pv[i] - pv[prev]) * t;
            ++m;
         }

         if (inCur) {
            qx[m] = px[i];
            qy[m] = py[i];
            qu[m] = pu[i];
            qv[m] = pv[i];
            ++m;
         }
      }

      if (m >= 3) {
         for(int i = 1; i < m - 1; ++i) {
            emitTexturedVertex(entry, consumer, qx[0], qy[0], z, qu[0], qv[0], alpha);
            emitTexturedVertex(entry, consumer, qx[i], qy[i], z, qu[i], qv[i], alpha);
            emitTexturedVertex(entry, consumer, qx[i + 1], qy[i + 1], z, qu[i + 1], qv[i + 1], alpha);
            emitTexturedVertex(entry, consumer, qx[i + 1], qy[i + 1], z, qu[i + 1], qv[i + 1], alpha);
         }

      }
   }

   private static void drawWipeGlow(Pose entry, MultiBufferSource vertexConsumers, float x1, float x2, float y0, float y1, float z, float nx, float ny, float t0) {
      float band = (y1 - y0) * 0.2F;
      float[] ax = new float[]{x1, x2, x2, x1};
      float[] ay = new float[]{y0, y0, y1, y1};
      float[] bx = new float[10];
      float[] by = new float[10];
      int n = clipGlow(ax, ay, 4, nx, ny, t0, true, bx, by);
      if (n >= 3) {
         float[] cx = new float[10];
         float[] cy = new float[10];
         n = clipGlow(bx, by, n, nx, ny, t0 + band, false, cx, cy);
         if (n >= 3) {
            VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entityTranslucent(FLAT_WHITE));

            for(int i = 1; i < n - 1; ++i) {
               emitGlowVertex(consumer, entry, cx[0], cy[0], z, nx, ny, t0, band);
               emitGlowVertex(consumer, entry, cx[i], cy[i], z, nx, ny, t0, band);
               emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], z, nx, ny, t0, band);
               emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], z, nx, ny, t0, band);
            }

         }
      }
   }

   private static int clipGlow(float[] sx, float[] sy, int count, float nx, float ny, float threshold, boolean keepGreater, float[] ox, float[] oy) {
      int m = 0;

      for(int i = 0; i < count; ++i) {
         int prev = (i + count - 1) % count;
         float fPrev = nx * sx[prev] + ny * sy[prev] - threshold;
         float fCur = nx * sx[i] + ny * sy[i] - threshold;
         boolean inPrev = keepGreater ? fPrev >= 0.0F : fPrev <= 0.0F;
         boolean inCur = keepGreater ? fCur >= 0.0F : fCur <= 0.0F;
         if (inPrev != inCur) {
            float t = fPrev / (fPrev - fCur);
            ox[m] = sx[prev] + (sx[i] - sx[prev]) * t;
            oy[m] = sy[prev] + (sy[i] - sy[prev]) * t;
            ++m;
         }

         if (inCur) {
            ox[m] = sx[i];
            oy[m] = sy[i];
            ++m;
         }
      }

      return m;
   }

   private static void emitGlowVertex(VertexConsumer consumer, Pose entry, float x, float y, float z, float nx, float ny, float t0, float band) {
      float s = nx * x + ny * y;
      float f = Math.max(0.0F, Math.min(1.0F, (s - t0) / band));
      float a = 0.2F * (1.0F - f);
      int light = 15728880;
      consumer.vertex(entry.pose(), x, y, z).color(255, 255, 255, Math.max(0, Math.min(255, Math.round(a * 255.0F)))).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
   }

   private static void emitTexturedVertex(Pose entry, VertexConsumer consumer, float x, float y, float z, float u, float v, float alpha) {
      int light = 15728880;
      int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
      consumer.vertex(entry.pose(), x, y, z).color(255, 255, 255, a).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
   }

   private static void texturedQuad(Pose entry, VertexConsumer consumer, float x1, float x2, float y0, float y1, float z, float u0, float u1, float vBottom, float vTop, float alpha) {
      int light = 15728880;
      int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
      consumer.vertex(entry.pose(), x1, y0, z).color(255, 255, 255, a).uv(u0, vBottom).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
      consumer.vertex(entry.pose(), x2, y0, z).color(255, 255, 255, a).uv(u1, vBottom).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
      consumer.vertex(entry.pose(), x2, y1, z).color(255, 255, 255, a).uv(u1, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
      consumer.vertex(entry.pose(), x1, y1, z).color(255, 255, 255, a).uv(u0, vTop).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
   }

   private static void drawFlat(PoseStack matrices, MultiBufferSource vertexConsumers, RawMesh mesh, int light, float r, float g, float b) {
      if (mesh != null) {
         VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entitySolid(FLAT_WHITE));
         Pose entry = matrices.last();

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
      switch(facing) {
      case NORTH:
         var10000 = 180.0F;
         break;
      case EAST:
         var10000 = 90.0F;
         break;
      case WEST:
         var10000 = 270.0F;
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
