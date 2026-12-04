package dev.js.mtrheadlight.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Button.OnPress;
import net.minecraft.client.gui.components.Button.OnTooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class Buttons {
   private Buttons() {
   }

   public static Buttons.Builder builder(Component message, OnPress onPress) {
      return new Buttons.Builder(message, onPress);
   }

   public static final class Builder {
      private final Component message;
      private final OnPress onPress;
      private Component tooltip;
      private int x;
      private int y;
      private int width = 200;
      private int height = 20;

      private Builder(Component message, OnPress onPress) {
         this.message = message;
         this.onPress = onPress;
      }

      public Buttons.Builder dimensions(int x, int y, int width, int height) {
         this.x = x;
         this.y = y;
         this.width = width;
         this.height = height;
         return this;
      }

      public Buttons.Builder tooltip(Component text) {
         this.tooltip = text;
         return this;
      }

      public Button build() {
         if (this.tooltip == null) {
            return new Button(this.x, this.y, this.width, this.height, this.message, this.onPress, Button.NO_TOOLTIP);
         } else {
            Component tip = this.tooltip;
            OnTooltip supplier = (button, matrices, mouseX, mouseY) -> {
               Screen screen = Minecraft.getInstance().screen;
               if (screen != null) {
                  screen.renderTooltip(matrices, tip, mouseX, mouseY);
               }

            };
            return new Button(this.x, this.y, this.width, this.height, this.message, this.onPress, supplier);
         }
      }
   }
}
