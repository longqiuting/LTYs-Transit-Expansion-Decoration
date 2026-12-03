package dev.js.mtrheadlight.xiamen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;

final class ChevronArrow {
   static final float INV_SQRT2 = 0.70710677F;
   static final float SPAN_RATIO = 1.415F;

   private ChevronArrow() {
   }

   static float notchInset(float thickness) {
      return thickness * 2.0F * 0.70710677F;
   }

   static float width(float thickness) {
      return thickness * 2.1221068F;
   }

   static void paintRibbon(Graphics2D g, Color color, float tailX, float tipX, float cy, float lineWidth, float spanRatio, boolean rightward) {
      paint(g, color, tailX, tipX, cy, lineWidth, lineWidth * spanRatio, rightward);
   }

   static void paintStandalone(Graphics2D g, Color color, float tipX, float cy, float height, float thickRatio, float lenRatio, boolean rightward) {
      float t = height * thickRatio;
      float span = Math.max(t * 0.4F, (height - t * 0.70710677F) / 2.0F);
      float sign = rightward ? 1.0F : -1.0F;
      float tailX = tipX - sign * height * lenRatio;
      paint(g, color, tailX, tipX, cy, t, span, rightward);
   }

   static void paint(Graphics2D g, Color color, float tailX, float tipX, float cy, float thickness, float span, boolean rightward) {
      float sign = rightward ? 1.0F : -1.0F;
      float vertexX = tipX - sign * thickness * 0.70710677F;
      float notchX = vertexX - sign * thickness * 0.70710677F;
      float backX = vertexX - sign * span;
      g.setColor(color);
      g.setStroke(new BasicStroke(thickness, 0, 0));
      Path2D.Float v = new Path2D.Float();
      v.moveTo(backX, cy - span);
      v.lineTo(vertexX, cy);
      v.lineTo(backX, cy + span);
      g.draw(v);
      float half = thickness / 2.0F;
      float shaftEnd = notchX + sign * thickness * 0.15F;
      float x0 = Math.min(tailX, shaftEnd);
      float w = Math.abs(shaftEnd - tailX);
      if (w > 0.5F) {
         g.fill(new Rectangle2D.Float(x0, cy - half, w, thickness));
      }

   }
}
