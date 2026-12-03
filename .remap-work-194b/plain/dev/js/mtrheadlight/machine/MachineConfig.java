package dev.js.mtrheadlight.machine;

public record MachineConfig(int mode, int colorSource, int custom, int line, String text, boolean scroll, int caps) {
   public static final int CAP_MODE = 1;
   public static final int CAP_COLOR = 2;
   public static final int CAP_LED = 4;
   public static final String DEFAULT_TEXT = "\u6b63\u5e38\u670d\u52a1";

   public boolean supports(int cap) {
      return (this.caps & cap) != 0;
   }

   public MachineConfig with(int newMode, int newSource, int newCustom, int newLine, String newText, boolean newScroll) {
      return new MachineConfig(newMode, newSource, newCustom, newLine, newText, newScroll, this.caps);
   }

   public MachineConfig normalized() {
      String safeText = this.text != null && !this.text.isBlank() ? this.text : "\u6b63\u5e38\u670d\u52a1";
      return this.with(clamp(this.mode, 0, 2), clamp(this.colorSource, 0, 2), this.custom & 16777215, this.line & 16777215, safeText, this.scroll);
   }

   private static int clamp(int value, int min, int max) {
      return Math.max(min, Math.min(max, value));
   }
}
