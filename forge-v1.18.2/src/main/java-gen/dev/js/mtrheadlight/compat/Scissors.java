package dev.js.mtrheadlight.compat;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

public final class Scissors {
   private Scissors() {
   }

   public static void enable(Minecraft client, int x1, int y1, int x2, int y2) {
      Window window = client.getWindow();
      double scale = window.getGuiScale();
      int framebufferHeight = window.getHeight();
      RenderSystem.enableScissor((int)((double)x1 * scale), (int)((double)framebufferHeight - (double)y2 * scale), (int)((double)(x2 - x1) * scale), (int)((double)(y2 - y1) * scale));
   }

   public static void disable() {
      RenderSystem.disableScissor();
   }
}
