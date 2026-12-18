package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Font.DisplayMode;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class PidsXiamenText {
   static final ResourceLocation HEITI = new ResourceLocation("mtrlte", "heiti");
   static final Style FONT = Style.EMPTY.withFont(HEITI);

   private PidsXiamenText() {
   }

   static Style font() {
      return FONT;
   }

   static Component styled(String text) {
      return styled(text, HEITI);
   }

   static Component styled(String text, ResourceLocation font) {
      return Component.literal(text == null ? "" : text).setStyle(Style.EMPTY.withFont(font == null ? HEITI : font));
   }

   static Component styled(Component text) {
      return text == null ? Component.empty().setStyle(FONT) : text.copy().withStyle((style) -> style.withFont(HEITI));
   }

   public static void drawRun(PoseStack matrices, Font textRenderer, MultiBufferSource immediate, PidsXiamenText.Segment[] segments, float x, float boxTop, float boxHeight, PidsXiamenLayout.HAlign align, float maxWidth, float clipLeft, float clipRight) {
      drawRun(matrices, textRenderer, immediate, segments, x, boxTop, boxHeight, align, maxWidth, clipLeft, clipRight, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);
   }

   public static void drawRun(PoseStack matrices, Font textRenderer, MultiBufferSource immediate, PidsXiamenText.Segment[] segments, float x, float boxTop, float boxHeight, PidsXiamenLayout.HAlign align, float maxWidth, float clipLeft, float clipRight, float clipTop, float clipBottom) {
      drawRun(matrices, textRenderer, immediate, segments, x, boxTop, boxHeight, align, maxWidth, clipLeft, clipRight, clipTop, clipBottom, HEITI);
   }

   public static void drawRun(PoseStack matrices, Font textRenderer, MultiBufferSource immediate, PidsXiamenText.Segment[] segments, float x, float boxTop, float boxHeight, PidsXiamenLayout.HAlign align, float maxWidth, float clipLeft, float clipRight, float clipTop, float clipBottom, ResourceLocation font) {
      if (segments != null && segments.length != 0) {
         float total = 0.0F;

         for(PidsXiamenText.Segment segment : segments) {
            total += width(textRenderer, segment.text(), segment.size(), font);
         }

         float shrink = 1.0F;
         if (maxWidth > 0.0F && total > maxWidth) {
            shrink = maxWidth / total;
            total = maxWidth;
         }

         float var10001;
         switch(align) {
         case LEFT:
            var10001 = 0.0F;
            break;
         case CENTER:
            var10001 = -total * 0.5F;
            break;
         case RIGHT:
            var10001 = -total;
            break;
         default:
            throw new IncompatibleClassChangeError();
         }

         float startX = x + var10001;
         float bottom = boxTop + boxHeight;
         float cursor = startX;
         boolean clip = !Float.isInfinite(clipLeft) || !Float.isInfinite(clipRight) || !Float.isInfinite(clipTop) || !Float.isInfinite(clipBottom);
         Matrix4f world = clip ? new Matrix4f(matrices.last().pose()) : null;
         MultiBufferSource provider = (MultiBufferSource)(clip ? new PidsXiamenText.ClippingProvider(immediate, clipLeft, clipRight, clipTop, clipBottom, world) : immediate);

         for(PidsXiamenText.Segment segment : segments) {
            if (segment.text() != null && !segment.text().isEmpty()) {
               float size = Math.max(1.0F, segment.size() * shrink);
               float scale = size / 8.0F;
               blit(textRenderer, provider, segment.text(), cursor, bottom - size, scale, segment.color(), clip ? new PoseStack() : matrices, font);
               cursor += (float)textRenderer.width(styled(segment.text(), font)) * scale;
            }
         }

      }
   }

   public static void drawRunWithPlane(PoseStack matrices, Font textRenderer, MultiBufferSource immediate, PidsXiamenText.Segment[] segments, float x, float boxTop, float boxHeight, PidsXiamenLayout.HAlign align, float maxWidth, ResourceLocation font, float clipLeft, float clipRight, float nx, float ny, float threshold) {
      if (segments != null && segments.length != 0) {
         float total = 0.0F;

         for(PidsXiamenText.Segment segment : segments) {
            total += width(textRenderer, segment.text(), segment.size(), font);
         }

         float shrink = 1.0F;
         if (maxWidth > 0.0F && total > maxWidth) {
            shrink = maxWidth / total;
            total = maxWidth;
         }

         float var10001;
         switch(align) {
         case LEFT:
            var10001 = 0.0F;
            break;
         case CENTER:
            var10001 = -total * 0.5F;
            break;
         case RIGHT:
            var10001 = -total;
            break;
         default:
            throw new IncompatibleClassChangeError();
         }

         float startX = x + var10001;
         float bottom = boxTop + boxHeight;
         float cursor = startX;
         Matrix4f world = new Matrix4f(matrices.last().pose());
         MultiBufferSource provider = new PidsXiamenText.PlaneClippingProvider(immediate, clipLeft, clipRight, nx, ny, threshold, world);

         for(PidsXiamenText.Segment segment : segments) {
            if (segment.text() != null && !segment.text().isEmpty()) {
               float size = Math.max(1.0F, segment.size() * shrink);
               float scale = size / 8.0F;
               blit(textRenderer, provider, segment.text(), cursor, bottom - size, scale, segment.color(), new PoseStack(), font);
               cursor += (float)textRenderer.width(styled(segment.text(), font)) * scale;
            }
         }

      }
   }

   public static float width(Font textRenderer, String text, float size) {
      return width(textRenderer, text, size, HEITI);
   }

   public static float width(Font textRenderer, String text, float size, ResourceLocation font) {
      return text != null && !text.isEmpty() ? (float)textRenderer.width(styled(text, font)) * (size / 8.0F) : 0.0F;
   }

   private static void blit(Font textRenderer, MultiBufferSource provider, String text, float x, float yTop, float scale, int color, PoseStack stack, ResourceLocation font) {
      stack.pushPose();

      try {
         stack.translate(x, yTop, 0.0F);
         stack.scale(scale, scale, 1.0F);
         textRenderer.drawInBatch(styled(text, font), 0.0F, 0.0F, color, false, stack.last().pose(), provider, DisplayMode.NORMAL, 0, 15728880);
      } finally {
         stack.popPose();
      }

   }

   private static final class ClippingConsumer implements VertexConsumer {
      private VertexConsumer delegate;
      private final float left;
      private final float right;
      private final float top;
      private final float bottom;
      private final Matrix4f world;
      private final float[] xs = new float[4];
      private final float[] ys = new float[4];
      private final float[] zs = new float[4];
      private final float[] us = new float[4];
      private final float[] vs = new float[4];
      private int count;
      private int done;
      private int red = 255;
      private int green = 255;
      private int blue = 255;
      private int alpha = 255;
      private int lightU = -1;
      private int lightV = -1;
      private int overlayU;
      private int overlayV;
      private boolean hasOverlay;
      private boolean hasNormal;
      private float nx;
      private float ny = 1.0F;
      private float nz;
      private final Vector4f vector = new Vector4f();

      ClippingConsumer(float left, float right, float top, float bottom, Matrix4f world) {
         this.left = left;
         this.right = right;
         this.top = top;
         this.bottom = bottom;
         this.world = world;
      }

      void bind(VertexConsumer delegate) {
         this.delegate = delegate;
      }

      public VertexConsumer vertex(double x, double y, double z) {
         this.raw((float)x, (float)y, (float)z);
         return this;
      }

      public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z) {
         this.vector.set(x, y, z, 1.0F);
         matrix.transform(this.vector);
         this.raw(this.vector.x(), this.vector.y(), this.vector.z());
         return this;
      }

      private void raw(float x, float y, float z) {
         if (this.count >= 4) {
            this.flush();
         }

         this.xs[this.count] = x;
         this.ys[this.count] = y;
         this.zs[this.count] = z;
         ++this.count;
      }

      public VertexConsumer color(int r, int g, int b, int a) {
         this.red = r;
         this.green = g;
         this.blue = b;
         this.alpha = a;
         return this;
      }

      public VertexConsumer uv(float u, float v) {
         if (this.count > 0) {
            this.us[this.count - 1] = u;
            this.vs[this.count - 1] = v;
         }

         return this;
      }

      public VertexConsumer overlayCoords(int u, int v) {
         this.overlayU = u;
         this.overlayV = v;
         this.hasOverlay = true;
         return this;
      }

      public VertexConsumer uv2(int u, int v) {
         this.lightU = u;
         this.lightV = v;
         return this;
      }

      public VertexConsumer normal(float x, float y, float z) {
         this.nx = x;
         this.ny = y;
         this.nz = z;
         this.hasNormal = true;
         return this;
      }

      public void defaultColor(int r, int g, int b, int a) {
         if (this.delegate != null) {
            this.delegate.defaultColor(r, g, b, a);
         }

      }

      public void unsetDefaultColor() {
         if (this.delegate != null) {
            this.delegate.unsetDefaultColor();
         }

      }

      public void endVertex() {
         ++this.done;
         if (this.done >= 4) {
            this.flush();
         }

      }

      private void flush() {
         int n = this.count;
         this.count = 0;
         this.done = 0;
         if (n > 0) {
            if (n < 4) {
               for(int i = 0; i < n; ++i) {
                  this.emit(this.xs[i], this.ys[i], this.zs[i], this.us[i], this.vs[i]);
               }

            } else {
               float x0 = this.xs[0];
               float x1 = this.xs[0];
               int i0 = 0;
               int i1 = 0;
               float y0 = this.ys[0];
               float y1 = this.ys[0];
               int j0 = 0;
               int j1 = 0;

               for(int i = 1; i < 4; ++i) {
                  if (this.xs[i] < x0) {
                     x0 = this.xs[i];
                     i0 = i;
                  }

                  if (this.xs[i] > x1) {
                     x1 = this.xs[i];
                     i1 = i;
                  }

                  if (this.ys[i] < y0) {
                     y0 = this.ys[i];
                     j0 = i;
                  }

                  if (this.ys[i] > y1) {
                     y1 = this.ys[i];
                     j1 = i;
                  }
               }

               if (!(x1 <= this.left) && !(x0 >= this.right) && !(y1 <= this.top) && !(y0 >= this.bottom)) {
                  float dx = x1 - x0;
                  float uAtLeft = this.us[i0];
                  float du = this.us[i1] - uAtLeft;
                  float dy = y1 - y0;
                  float vAtTop = this.vs[j0];
                  float dv = this.vs[j1] - vAtTop;
                  boolean clipY = !Float.isInfinite(this.top) || !Float.isInfinite(this.bottom);

                  for(int i = 0; i < 4; ++i) {
                     float clampedX = Math.max(this.left, Math.min(this.right, this.xs[i]));
                     float clampedY = clipY ? Math.max(this.top, Math.min(this.bottom, this.ys[i])) : this.ys[i];
                     float u;
                     if (!(Math.abs(dx) < 1.0E-4F) && !(Math.abs(du) < 1.0E-6F)) {
                        u = uAtLeft + (clampedX - x0) / dx * du;
                     } else {
                        u = this.us[i];
                     }

                     float v;
                     if (clipY && !(Math.abs(dy) < 1.0E-4F) && !(Math.abs(dv) < 1.0E-6F)) {
                        v = vAtTop + (clampedY - y0) / dy * dv;
                     } else {
                        v = this.vs[i];
                     }

                     this.emit(clampedX, clampedY, this.zs[i], u, v);
                  }

               }
            }
         }
      }

      private void emit(float x, float y, float z, float u, float v) {
         if (this.delegate != null) {
            this.delegate.vertex(this.world, x, y, z).color(this.red, this.green, this.blue, this.alpha).uv(u, v);
            if (this.hasOverlay) {
               this.delegate.overlayCoords(this.overlayU, this.overlayV);
            }

            if (this.lightU >= 0) {
               this.delegate.uv2(this.lightU, this.lightV);
            }

            if (this.hasNormal) {
               this.delegate.normal(this.nx, this.ny, this.nz);
            }

            this.delegate.endVertex();
         }
      }
   }

   private static final class ClippingProvider implements MultiBufferSource {
      private final MultiBufferSource delegate;
      private final float left;
      private final float right;
      private final float top;
      private final float bottom;
      private final Matrix4f world;
      private final PidsXiamenText.ClippingConsumer consumer;

      ClippingProvider(MultiBufferSource delegate, float left, float right, float top, float bottom, Matrix4f world) {
         this.delegate = delegate;
         this.left = left;
         this.right = right;
         this.top = top;
         this.bottom = bottom;
         this.world = world;
         this.consumer = new PidsXiamenText.ClippingConsumer(left, right, top, bottom, world);
      }

      public VertexConsumer getBuffer(RenderType layer) {
         this.consumer.bind(this.delegate.getBuffer(layer));
         return this.consumer;
      }
   }

   private static final class PlaneClippingConsumer implements VertexConsumer {
      private VertexConsumer delegate;
      private final float clipLeft;
      private final float clipRight;
      private final float nx;
      private final float ny;
      private final float threshold;
      private final Matrix4f world;
      private final float[] xs = new float[4];
      private final float[] ys = new float[4];
      private final float[] zs = new float[4];
      private final float[] us = new float[4];
      private final float[] vs = new float[4];
      private int count;
      private int done;
      private int red = 255;
      private int green = 255;
      private int blue = 255;
      private int alpha = 255;
      private int lightU = -1;
      private int lightV = -1;
      private int overlayU;
      private int overlayV;
      private boolean hasOverlay;
      private boolean hasNormal;
      private float normalX;
      private float normalY = 1.0F;
      private float normalZ;
      private final Vector4f vector = new Vector4f();

      PlaneClippingConsumer(float clipLeft, float clipRight, float nx, float ny, float threshold, Matrix4f world) {
         this.clipLeft = clipLeft;
         this.clipRight = clipRight;
         this.nx = nx;
         this.ny = ny;
         this.threshold = threshold;
         this.world = world;
      }

      void bind(VertexConsumer delegate) {
         this.delegate = delegate;
      }

      public VertexConsumer vertex(double x, double y, double z) {
         this.raw((float)x, (float)y, (float)z);
         return this;
      }

      public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z) {
         this.vector.set(x, y, z, 1.0F);
         matrix.transform(this.vector);
         this.raw(this.vector.x(), this.vector.y(), this.vector.z());
         return this;
      }

      private void raw(float x, float y, float z) {
         if (this.count >= 4) {
            this.flush();
         }

         this.xs[this.count] = x;
         this.ys[this.count] = y;
         this.zs[this.count] = z;
         ++this.count;
      }

      public VertexConsumer color(int r, int g, int b, int a) {
         this.red = r;
         this.green = g;
         this.blue = b;
         this.alpha = a;
         return this;
      }

      public VertexConsumer uv(float u, float v) {
         if (this.count > 0) {
            this.us[this.count - 1] = u;
            this.vs[this.count - 1] = v;
         }

         return this;
      }

      public VertexConsumer overlayCoords(int u, int v) {
         this.overlayU = u;
         this.overlayV = v;
         this.hasOverlay = true;
         return this;
      }

      public VertexConsumer uv2(int u, int v) {
         this.lightU = u;
         this.lightV = v;
         return this;
      }

      public VertexConsumer normal(float x, float y, float z) {
         this.normalX = x;
         this.normalY = y;
         this.normalZ = z;
         this.hasNormal = true;
         return this;
      }

      public void defaultColor(int r, int g, int b, int a) {
         if (this.delegate != null) {
            this.delegate.defaultColor(r, g, b, a);
         }

      }

      public void unsetDefaultColor() {
         if (this.delegate != null) {
            this.delegate.unsetDefaultColor();
         }

      }

      public void endVertex() {
         ++this.done;
         if (this.done >= 4) {
            this.flush();
         }

      }

      private void flush() {
         int n = this.count;
         this.count = 0;
         this.done = 0;
         if (n > 0) {
            if (n < 4) {
               for(int i = 0; i < n; ++i) {
                  this.emit(this.xs[i], this.ys[i], this.zs[i], this.us[i], this.vs[i]);
               }

            } else {
               float[] px = new float[12];
               float[] py = new float[12];
               float[] pz = new float[12];
               float[] pu = new float[12];
               float[] pv = new float[12];
               float[] qx = new float[12];
               float[] qy = new float[12];
               float[] qz = new float[12];
               float[] qu = new float[12];
               float[] qv = new float[12];
               int m = n;

               for(int i = 0; i < n; ++i) {
                  px[i] = this.xs[i];
                  py[i] = this.ys[i];
                  pz[i] = this.zs[i];
                  pu[i] = this.us[i];
                  pv[i] = this.vs[i];
               }

               if (this.clipLeft > Float.NEGATIVE_INFINITY) {
                  m = clipPlane(px, py, pz, pu, pv, n, 1.0F, 0.0F, this.clipLeft, qx, qy, qz, qu, qv);
                  m = copy(qx, qy, qz, qu, qv, m, px, py, pz, pu, pv);
               }

               if (this.clipRight < Float.POSITIVE_INFINITY) {
                  m = clipPlane(px, py, pz, pu, pv, m, -1.0F, 0.0F, -this.clipRight, qx, qy, qz, qu, qv);
                  m = copy(qx, qy, qz, qu, qv, m, px, py, pz, pu, pv);
               }

               m = clipPlane(px, py, pz, pu, pv, m, this.nx, this.ny, this.threshold, qx, qy, qz, qu, qv);
               m = copy(qx, qy, qz, qu, qv, m, px, py, pz, pu, pv);
               if (m >= 3) {
                  for(int i = 1; i < m - 1; ++i) {
                     this.emit(px[0], py[0], pz[0], pu[0], pv[0]);
                     this.emit(px[i], py[i], pz[i], pu[i], pv[i]);
                     this.emit(px[i + 1], py[i + 1], pz[i + 1], pu[i + 1], pv[i + 1]);
                     this.emit(px[i + 1], py[i + 1], pz[i + 1], pu[i + 1], pv[i + 1]);
                  }

               }
            }
         }
      }

      private static int clipPlane(float[] sx, float[] sy, float[] sz, float[] su, float[] sv, int count, float a, float b, float c, float[] ox, float[] oy, float[] oz, float[] ou, float[] ov) {
         int m = 0;

         for(int i = 0; i < count; ++i) {
            int prev = (i + count - 1) % count;
            float fPrev = a * sx[prev] + b * sy[prev] - c;
            float fCur = a * sx[i] + b * sy[i] - c;
            boolean inPrev = fPrev >= 0.0F;
            boolean inCur = fCur >= 0.0F;
            if (inPrev != inCur) {
               float t = fPrev / (fPrev - fCur);
               ox[m] = sx[prev] + (sx[i] - sx[prev]) * t;
               oy[m] = sy[prev] + (sy[i] - sy[prev]) * t;
               oz[m] = sz[prev] + (sz[i] - sz[prev]) * t;
               ou[m] = su[prev] + (su[i] - su[prev]) * t;
               ov[m] = sv[prev] + (sv[i] - sv[prev]) * t;
               ++m;
            }

            if (inCur) {
               ox[m] = sx[i];
               oy[m] = sy[i];
               oz[m] = sz[i];
               ou[m] = su[i];
               ov[m] = sv[i];
               ++m;
            }
         }

         return m;
      }

      private static int copy(float[] sx, float[] sy, float[] sz, float[] su, float[] sv, int count, float[] ox, float[] oy, float[] oz, float[] ou, float[] ov) {
         for(int i = 0; i < count; ++i) {
            ox[i] = sx[i];
            oy[i] = sy[i];
            oz[i] = sz[i];
            ou[i] = su[i];
            ov[i] = sv[i];
         }

         return count;
      }

      private void emit(float x, float y, float z, float u, float v) {
         if (this.delegate != null) {
            this.delegate.vertex(this.world, x, y, z).color(this.red, this.green, this.blue, this.alpha).uv(u, v);
            if (this.hasOverlay) {
               this.delegate.overlayCoords(this.overlayU, this.overlayV);
            }

            if (this.lightU >= 0) {
               this.delegate.uv2(this.lightU, this.lightV);
            }

            if (this.hasNormal) {
               this.delegate.normal(this.normalX, this.normalY, this.normalZ);
            }

            this.delegate.endVertex();
         }
      }
   }

   private static final class PlaneClippingProvider implements MultiBufferSource {
      private final MultiBufferSource delegate;
      private final float clipLeft;
      private final float clipRight;
      private final Matrix4f world;
      private final PidsXiamenText.PlaneClippingConsumer consumer;

      PlaneClippingProvider(MultiBufferSource delegate, float clipLeft, float clipRight, float nx, float ny, float threshold, Matrix4f world) {
         this.delegate = delegate;
         this.clipLeft = clipLeft;
         this.clipRight = clipRight;
         this.world = world;
         this.consumer = new PidsXiamenText.PlaneClippingConsumer(clipLeft, clipRight, nx, ny, threshold, world);
      }

      public VertexConsumer getBuffer(RenderType layer) {
         this.consumer.bind(this.delegate.getBuffer(layer));
         return this.consumer;
      }
   }

   public static record Segment(String text, float size, int color) {
   }
}
