package dev.js.mtrheadlight.compat;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Button.OnPress;
import net.minecraft.network.chat.Component;

public final class ButtonWidgetBuilder {
   private ButtonWidgetBuilder() {
   }

   public static ButtonWidgetBuilder.Builder create(Component message, OnPress onPress) {
      return new ButtonWidgetBuilder.Builder(message, onPress);
   }

   public static final class Builder {
      private final Component message;
      private final OnPress onPress;
      private int x;
      private int y;
      private int width = 150;
      private int height = 20;
      private Tooltip tooltip;

      private Builder(Component message, OnPress onPress) {
         this.message = message;
         this.onPress = onPress;
      }

      public ButtonWidgetBuilder.Builder dimensions(int x, int y, int width, int height) {
         this.x = x;
         this.y = y;
         this.width = width;
         this.height = height;
         return this;
      }

      public ButtonWidgetBuilder.Builder tooltip(Tooltip tooltip) {
         this.tooltip = tooltip;
         return this;
      }

      public ButtonWidgetBuilder.Builder position(int x, int y) {
         this.x = x;
         this.y = y;
         return this;
      }

      public Button build() {
         return new Button(this.x, this.y, this.width, this.height, this.message, this.onPress);
      }
   }
}
