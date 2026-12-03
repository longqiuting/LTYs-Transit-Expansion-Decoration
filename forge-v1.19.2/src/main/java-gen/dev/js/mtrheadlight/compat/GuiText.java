package dev.js.mtrheadlight.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.Component;

public final class GuiText {
   private GuiText() {
   }

   public static void drawCenteredWithShadow(PoseStack matrices, Font textRenderer, Component text, int centerX, int y, int color) {
      GuiComponent.drawCenteredString(matrices, textRenderer, text.getVisualOrderText(), centerX, y, color);
   }

   public static void drawBorder(PoseStack matrices, int x, int y, int width, int height, int color) {
      if (width > 0 && height > 0) {
         GuiComponent.fill(matrices, x, y, x + width, y + 1, color);
         GuiComponent.fill(matrices, x, y + height - 1, x + width, y + height, color);
         GuiComponent.fill(matrices, x, y + 1, x + 1, y + height - 1, color);
         GuiComponent.fill(matrices, x + width - 1, y + 1, x + width, y + height - 1, color);
      }
   }
}
