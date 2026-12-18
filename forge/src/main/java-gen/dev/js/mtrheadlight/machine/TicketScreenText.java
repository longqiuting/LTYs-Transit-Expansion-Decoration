package dev.js.mtrheadlight.machine;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenLayout;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

public final class TicketScreenText {
   public static final float PX_H = 40.0F;
   public static final float PAD_Y = 5.0F;
   public static final float USABLE_H = 30.0F;
   public static final float PAD_X = 4.0F;
   public static final float EN_SIZE = 11.0F;
   public static final float CN_SIZE = 16.5F;
   public static final float LINE_GAP = 2.5F;
   public static final int TEXT_RGB = 16767037;
   public static final float SCROLL_SPEED = 0.044F;
   public static final float SCROLL_GAP = 32.0F;
   public static final float GLOW_ALPHA = 0.2F;
   public static final float GLOW_BAND_FRAC = 0.2F;
   private static final ResourceLocation FLAT_WHITE = new ResourceLocation("mtrlte", "textures/block/flat_white.png");
   public static final TicketScreenText.Style HEITI_YELLOW = new TicketScreenText.Style(new ResourceLocation("mtrlte", "heiti"), 16767037);
   public static final TicketScreenText.Style SONGTI_WHITE = new TicketScreenText.Style(new ResourceLocation("mtrlte", "songti"), 16777215);

   private TicketScreenText() {
   }

   public static TicketScreenText.Spec spec(float x1, float x2, float y0, float y1, float z, float pxWidth) {
      return new TicketScreenText.Spec(x1, x2, y0, y1, z, pxWidth);
   }

   public static TicketScreenText.Wipe wipe(float progress, float pxWidth) {
      double a = Math.toRadians(22.5D);
      float nx = (float)(-Math.sin(a));
      float ny = (float)(-Math.cos(a));
      float min = Float.MAX_VALUE;
      float max = -Float.MAX_VALUE;

      for(float[] p : new float[][]{{0.0F, 0.0F}, {pxWidth, 0.0F}, {0.0F, 40.0F}, {pxWidth, 40.0F}}) {
         float proj = nx * p[0] + ny * p[1];
         min = Math.min(min, proj);
         max = Math.max(max, proj);
      }

      float clamped = Math.max(0.0F, Math.min(1.0F, progress));
      return new TicketScreenText.Wipe(nx, ny, min - 1.0F + (max - min + 2.0F) * clamped);
   }

   public static void drawFixed(PoseStack matrices, MultiBufferSource vertexConsumers, Font textRenderer, TicketScreenText.Spec spec, String sentence, int align, TicketScreenText.Style style, int fitMode, float alpha, TicketScreenText.Wipe wipe) {
      if (vertexConsumers != null && sentence != null && !sentence.isEmpty() && !(alpha <= 0.0F)) {
         MultiBufferSource immediate = vertexConsumers;
         float innerW = spec.pxWidth() - 8.0F;
         TicketScreenText.Layout layout = layout(textRenderer, sentence, innerW, fitMode == 0, style);
         if (!layout.lines[0].isEmpty()) {
            float gap = 2.5F;
            float totalH = layout.sizes[0] + (layout.two ? gap + layout.sizes[1] : 0.0F);
            if (fitMode == 1) {
               TicketScreenText.Layout raw = layout(textRenderer, sentence, innerW, false, style);
               float rawTotal = raw.sizes[0] + (raw.two ? gap + raw.sizes[1] : 0.0F);
               float factor = Float.MAX_VALUE;
               if (raw.maxW > 0.0F) {
                  factor = Math.min(factor, innerW / raw.maxW);
               }

               if (rawTotal > 0.0F) {
                  factor = Math.min(factor, 30.0F / rawTotal);
               }

               if (factor == Float.MAX_VALUE) {
                  factor = 1.0F;
               }

               factor = Math.max(0.05F, factor);

               for(int i = 0; i < layout.lines.length; ++i) {
                  layout.lines[i] = raw.lines[i];
                  layout.sizes[i] = raw.sizes[i] * factor;
                  layout.widths[i] = raw.widths[i] * factor;
               }

               gap *= factor;
               totalH = layout.sizes[0] + (layout.two ? gap + layout.sizes[1] : 0.0F);
            }

            PoseStack stack = stackFor(matrices, spec);
            float top = 5.0F + (30.0F - totalH) * 0.5F + style.yOffset();
            PidsXiamenLayout.HAlign var10000;
            switch(align) {
            case 0:
               var10000 = PidsXiamenLayout.HAlign.LEFT;
               break;
            case 2:
               var10000 = PidsXiamenLayout.HAlign.RIGHT;
               break;
            default:
               var10000 = PidsXiamenLayout.HAlign.CENTER;
            }

            PidsXiamenLayout.HAlign hAlign = var10000;
            float var35;
            switch(align) {
            case 0:
               var35 = 4.0F;
               break;
            case 2:
               var35 = spec.pxWidth() - 4.0F;
               break;
            default:
               var35 = spec.pxWidth() * 0.5F;
            }

            float anchor = var35;
            int color = color(alpha, style.rgb());
            float y = top;
            float boundsMinX = Float.MAX_VALUE;
            float boundsMaxX = -Float.MAX_VALUE;
            float clipLeft = 4.0F;
            float clipRight = spec.pxWidth() - 4.0F;

            for(int i = 0; i < layout.lines.length; ++i) {
               drawLine(stack, immediate, textRenderer, layout.lines[i], layout.sizes[i], anchor, y, hAlign, color, 4.0F, clipRight, wipe, style.font());
               float w = layout.widths[i];
               switch(align) {
               case 0:
                  var35 = 4.0F;
                  break;
               case 2:
                  var35 = spec.pxWidth() - 4.0F - w;
                  break;
               default:
                  var35 = (spec.pxWidth() - w) * 0.5F;
               }

               float rawLeft = var35;
               float lineLeft = Math.max(4.0F, rawLeft);
               float lineRight = Math.min(clipRight, rawLeft + w);
               if (lineRight > lineLeft) {
                  boundsMinX = Math.min(boundsMinX, lineLeft);
                  boundsMaxX = Math.max(boundsMaxX, lineRight);
               }

               y += layout.sizes[i] + gap;
            }

            if (wipe != null && boundsMaxX > boundsMinX && totalH > 0.0F) {
               drawWipeGlow(vertexConsumers, stack, boundsMinX, boundsMaxX, top, top + totalH, wipe);
            }

         }
      }
   }

   private static void drawWipeGlow(MultiBufferSource vertexConsumers, PoseStack stack, float x0, float x1, float y0, float y1, TicketScreenText.Wipe wipe) {
      float nx = wipe.nx();
      float ny = wipe.ny();
      float t0 = wipe.threshold();
      float band = Math.max(1.0F, (y1 - y0) * 0.2F);
      float[] ax = new float[]{x0, x1, x1, x0};
      float[] ay = new float[]{y0, y0, y1, y1};
      float[] bx = new float[10];
      float[] by = new float[10];
      int n = clipHalfPlane(ax, ay, 4, nx, ny, t0, true, bx, by);
      if (n >= 3) {
         float[] cx = new float[10];
         float[] cy = new float[10];
         n = clipHalfPlane(bx, by, n, nx, ny, t0 + band, false, cx, cy);
         if (n >= 3) {
            VertexConsumer consumer = vertexConsumers.getBuffer(RenderType.entityTranslucent(FLAT_WHITE));
            Pose entry = stack.last();

            for(int i = 1; i < n - 1; ++i) {
               emitGlowVertex(consumer, entry, cx[0], cy[0], nx, ny, t0, band);
               emitGlowVertex(consumer, entry, cx[i], cy[i], nx, ny, t0, band);
               emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], nx, ny, t0, band);
               emitGlowVertex(consumer, entry, cx[i + 1], cy[i + 1], nx, ny, t0, band);
            }

         }
      }
   }

   private static int clipHalfPlane(float[] sx, float[] sy, int count, float nx, float ny, float threshold, boolean keepGreater, float[] ox, float[] oy) {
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

   private static void emitGlowVertex(VertexConsumer consumer, Pose entry, float x, float y, float nx, float ny, float t0, float band) {
      float s = nx * x + ny * y;
      float f = Math.max(0.0F, Math.min(1.0F, (s - t0) / band));
      float a = 0.2F * (1.0F - f);
      consumer.vertex(entry.pose(), x, y, 0.001F).color(255, 255, 255, Math.max(0, Math.min(255, Math.round(a * 255.0F)))).uv(0.5F, 0.5F).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(entry.normal(), 0.0F, 0.0F, 1.0F).endVertex();
   }

   public static long scrollDurationMs(Font textRenderer, TicketScreenText.Spec spec, String sentence, TicketScreenText.Style style) {
      TicketScreenText.Layout layout = layout(textRenderer, sentence, spec.pxWidth() - 8.0F, false, style);
      float innerW = spec.pxWidth() - 8.0F;
      float cycle = layout.maxW + 32.0F + innerW;
      return Math.max(1L, (long)Math.round(cycle / 0.044F));
   }

   public static void drawScroll(PoseStack matrices, MultiBufferSource vertexConsumers, Font textRenderer, TicketScreenText.Spec spec, String sentence, long localMs, TicketScreenText.Style style, float alpha) {
      if (vertexConsumers != null && sentence != null && !sentence.isEmpty() && !(alpha <= 0.0F)) {
         MultiBufferSource immediate = vertexConsumers;
         TicketScreenText.Layout layout = layout(textRenderer, sentence, spec.pxWidth() - 8.0F, false, style);
         PoseStack stack = stackFor(matrices, spec);
         float innerW = spec.pxWidth() - 8.0F;
         float cycle = layout.maxW + 32.0F + innerW;
         float travelled = (float)localMs * 0.044F % cycle;
         float left = spec.pxWidth() - 4.0F - travelled;
         float bottom = 5.0F + (30.0F - (layout.sizes[0] + (layout.two ? 2.5F + layout.sizes[1] : 0.0F))) * 0.5F + style.yOffset();
         int color = color(alpha, style.rgb());
         float y = bottom;

         for(int i = 0; i < layout.lines.length; ++i) {
            drawLine(stack, immediate, textRenderer, layout.lines[i], layout.sizes[i], left, y, PidsXiamenLayout.HAlign.LEFT, color, 4.0F, spec.pxWidth() - 4.0F, (TicketScreenText.Wipe)null, style.font());
            y += layout.sizes[i] + 2.5F;
         }

      }
   }

   private static PoseStack stackFor(PoseStack matrices, TicketScreenText.Spec spec) {
      float sx = (spec.x2() - spec.x1()) / spec.pxWidth();
      float sy = (spec.y1() - spec.y0()) / 40.0F;
      Matrix4f local = new Matrix4f(sx, 0.0F, 0.0F, 0.0F, 0.0F, -sy, 0.0F, 0.0F, 0.0F, 0.0F, 1.0F, 0.0F, spec.x1(), spec.y1(), spec.z(), 1.0F);
      PoseStack screenStack = new PoseStack();
      screenStack.last().pose().mul((new Matrix4f(matrices.last().pose())).mul(local));
      return screenStack;
   }

   private static int color(float alpha, int rgb) {
      int a = Math.max(4, Math.min(255, Math.round(alpha * 255.0F)));
      return a << 24 | rgb & 16777215;
   }

   private static TicketScreenText.Layout layout(Font tr, String sentence, float innerW, boolean truncate, TicketScreenText.Style style) {
      ResourceLocation font = style.font();
      float fontScale = style.scale() > 0.0F ? style.scale() : 1.0F;
      int bar = sentence.indexOf(124);
      String cn;
      String en;
      if (bar >= 0) {
         cn = sentence.substring(0, bar);
         en = sentence.substring(bar + 1);
         if (cn.isEmpty()) {
            cn = en;
            en = "";
         }
      } else if (containsCjk(sentence)) {
         cn = sentence;
         en = "";
      } else {
         cn = "";
         en = sentence;
      }

      boolean two = !cn.isEmpty() && !en.isEmpty();
      String[] lines = two ? new String[]{cn, en} : new String[]{cn.isEmpty() ? en : cn};
      float[] sizes;
      if (two) {
         sizes = new float[]{16.5F * fontScale, 11.0F * fontScale};
      } else {
         sizes = new float[]{(containsCjk(lines[0]) ? 16.5F : 11.0F) * fontScale};
      }

      if (truncate) {
         for(int i = 0; i < lines.length; ++i) {
            lines[i] = fitEllipsis(tr, lines[i], sizes[i], innerW, font);
         }
      }

      float[] widths = new float[lines.length];
      float maxW = 0.0F;

      for(int i = 0; i < lines.length; ++i) {
         widths[i] = PidsXiamenText.width(tr, lines[i], sizes[i], font);
         maxW = Math.max(maxW, widths[i]);
      }

      return new TicketScreenText.Layout(lines, sizes, widths, maxW, two);
   }

   private static String fitEllipsis(Font tr, String text, float size, float maxW, ResourceLocation font) {
      if (text != null && !text.isEmpty()) {
         if (PidsXiamenText.width(tr, text, size, font) <= maxW) {
            return text;
         } else {
            String ellipsis = "\u2026\u2026";
            float budget = maxW - PidsXiamenText.width(tr, "\u2026\u2026", size, font);
            if (budget <= 0.0F) {
               return "\u2026\u2026";
            } else {
               StringBuilder sb = new StringBuilder();

               int cp;
               for(int i = 0; i < text.length(); i += Character.charCount(cp)) {
                  cp = text.codePointAt(i);
                  String next = (new StringBuilder(sb)).appendCodePoint(cp).toString();
                  if (PidsXiamenText.width(tr, next, size, font) > budget) {
                     break;
                  }

                  sb.appendCodePoint(cp);
               }

               return String.valueOf(sb) + "\u2026\u2026";
            }
         }
      } else {
         return "";
      }
   }

   private static boolean containsCjk(String text) {
      for(int i = 0; i < text.length(); ++i) {
         char c = text.charAt(i);
         if (c >= 11904 && c <= '\u9fff' || c >= '\uf900' && c <= '\ufaff') {
            return true;
         }
      }

      return false;
   }

   private static void drawLine(PoseStack stack, MultiBufferSource immediate, Font tr, String text, float size, float anchor, float top, PidsXiamenLayout.HAlign align, int color, float clipLeft, float clipRight, TicketScreenText.Wipe wipe, ResourceLocation font) {
      if (text != null && !text.isEmpty()) {
         PidsXiamenText.Segment[] segments = new PidsXiamenText.Segment[]{new PidsXiamenText.Segment(text, size, color)};
         if (wipe != null) {
            PidsXiamenText.drawRunWithPlane(stack, tr, immediate, segments, anchor, top, size, align, 0.0F, font, clipLeft, clipRight, wipe.nx(), wipe.ny(), wipe.threshold());
         } else {
            PidsXiamenText.drawRun(stack, tr, immediate, segments, anchor, top, size, align, 0.0F, clipLeft, clipRight, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, font);
         }

      }
   }

   private static record Layout(String[] lines, float[] sizes, float[] widths, float maxW, boolean two) {
   }

   public static record Spec(float x1, float x2, float y0, float y1, float z, float pxWidth) {
   }

   public static record Style(ResourceLocation font, int rgb, float scale, float yOffset) {
      public Style(ResourceLocation font, int rgb) {
         this(font, rgb, 1.0F, 0.0F);
      }
   }

   public static record Wipe(float nx, float ny, float threshold) {
   }
}
