package dev.js.mtrheadlight.compat;

import net.minecraft.network.chat.Component;

public final class Tooltip {
   private final Component text;

   private Tooltip(Component text) {
      this.text = text;
   }

   public static Tooltip of(Component text) {
      return new Tooltip(text);
   }

   public Component text() {
      return this.text;
   }
}
