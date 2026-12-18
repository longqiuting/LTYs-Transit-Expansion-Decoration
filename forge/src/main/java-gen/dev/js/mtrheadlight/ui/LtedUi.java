package dev.js.mtrheadlight.ui;

import net.minecraft.client.gui.GuiGraphics;

public final class LtedUi {
   public static final int ARGB_OVERLAY = -1072689136;
   public static final int ARGB_BACKGROUND = -15592942;
   public static final int ARGB_GRAY = -10066330;
   public static final int ARGB_LIGHT_GRAY = -5592406;
   public static final int PANEL_WIDTH = 144;
   public static final int LINE_HEIGHT = 10;
   public static final int SQUARE_SIZE = 20;

   private LtedUi() {
   }

   public static void overlay(GuiGraphics context, int width, int height) {
      context.fill(0, 0, width, height, -1072689136);
   }

   public static void panel(GuiGraphics context, int x, int y, int w, int h) {
      context.fill(x, y, x + w, y + h, -15592942);
      context.fill(x, y, x + w, y + 1, -10066330);
   }

   public static void divider(GuiGraphics context, int x, int y, int w) {
      context.fill(x, y, x + w, y + 1, -10066330);
   }
}
