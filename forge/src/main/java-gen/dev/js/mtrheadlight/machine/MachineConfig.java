package dev.js.mtrheadlight.machine;

import net.minecraft.nbt.CompoundTag;

public record MachineConfig(int mode, int colorSource, int custom, int line, int textColor, String text, int displayMode, int align, int fitMode, int caps, long stationId, int stationColor, long lineId) {
   public static final int CAP_MODE = 1;
   public static final int CAP_COLOR = 2;
   public static final int CAP_LED = 4;
   public static final String DEFAULT_TEXT = "\u6b63\u5e38\u670d\u52a1";
   public static final String DEFAULT_CN = "\u65e0\u7968\u636e\u6253\u5370";
   public static final String DEFAULT_EN = "Service Center - No Print";
   public static final String DEFAULT_SIGN = "\u65e0\u7968\u636e\u6253\u5370|Service Center - No Print";
   public static final int DEFAULT_TEXT_COLOR = 16767037;
   public static final int ALIGN_LEFT = 0;
   public static final int ALIGN_CENTER = 1;
   public static final int ALIGN_RIGHT = 2;
   public static final int DISPLAY_FIXED = 0;
   public static final int DISPLAY_SCROLL = 1;
   public static final int DISPLAY_FANCY = 2;
   public static final int FIT_TRUNCATE = 0;
   public static final int FIT_SCALE = 1;
   public static final int FIT_OVERFLOW = 2;

   public MachineConfig(int mode, int colorSource, int custom, int line, int textColor, String text, int displayMode, int align, int fitMode, int caps) {
      this(mode, colorSource, custom, line, textColor, text, displayMode, align, fitMode, caps, 0L, 0, 0L);
   }

   public boolean supports(int cap) {
      return (this.caps & cap) != 0;
   }

   public boolean scroll() {
      return this.displayMode == 1;
   }

   public MachineConfig with(int newMode, int newSource, int newCustom, int newLine, String newText, boolean ignoredScroll) {
      return new MachineConfig(newMode, newSource, newCustom, newLine, this.textColor, newText, this.displayMode, this.align, this.fitMode, this.caps, this.stationId, this.stationColor, this.lineId);
   }

   public MachineConfig withText(String newText) {
      return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor, newText, this.displayMode, this.align, this.fitMode, this.caps, this.stationId, this.stationColor, this.lineId);
   }

   public MachineConfig withTextColor(int newTextColor) {
      return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, newTextColor & 16777215, this.text, this.displayMode, this.align, this.fitMode, this.caps, this.stationId, this.stationColor, this.lineId);
   }

   public MachineConfig withDisplayMode(int newDisplayMode) {
      return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor, this.text, newDisplayMode, this.align, this.fitMode, this.caps, this.stationId, this.stationColor, this.lineId);
   }

   public MachineConfig withAlign(int newAlign) {
      return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor, this.text, this.displayMode, newAlign, this.fitMode, this.caps, this.stationId, this.stationColor, this.lineId);
   }

   public MachineConfig withFit(int newFitMode) {
      return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor, this.text, this.displayMode, this.align, newFitMode, this.caps, this.stationId, this.stationColor, this.lineId);
   }

   public MachineConfig withAppearance(int newSource, int newCustom, int newLine, long newStationId, int newStationColor, long newLineId) {
      return new MachineConfig(this.mode, newSource, newCustom & 16777215, newLine & 16777215, this.textColor, this.text, this.displayMode, this.align, this.fitMode, this.caps, newStationId, newStationColor & 16777215, newLineId);
   }

   public MachineConfig normalized() {
      return new MachineConfig(clamp(this.mode, 0, 2), clamp(this.colorSource, 0, 2), this.custom & 16777215, this.line & 16777215, this.textColor & 16777215, this.text == null ? "" : this.text, clamp(this.displayMode, 0, 2), clamp(this.align, 0, 2), clamp(this.fitMode, 0, 2), this.caps, Math.max(0L, this.stationId), this.stationColor & 16777215, Math.max(0L, this.lineId));
   }

   private static int clamp(int value, int min, int max) {
      return Math.max(min, Math.min(max, value));
   }

   public CompoundTag toNbt() {
      CompoundTag nbt = new CompoundTag();
      nbt.putInt("Mode", this.mode);
      nbt.putInt("ColorSource", this.colorSource);
      nbt.putInt("Custom", this.custom);
      nbt.putInt("Line", this.line);
      nbt.putInt("TextColor", this.textColor);
      nbt.putString("Text", this.text == null ? "" : this.text);
      nbt.putInt("DisplayMode", this.displayMode);
      nbt.putInt("Align", this.align);
      nbt.putInt("FitMode", this.fitMode);
      nbt.putInt("Caps", this.caps);
      nbt.putLong("StationId", this.stationId);
      nbt.putInt("StationColor", this.stationColor);
      nbt.putLong("LineId", this.lineId);
      return nbt;
   }

   public static MachineConfig fromNbt(CompoundTag nbt, int defaultCaps) {
      return nbt == null ? null : (new MachineConfig(nbt.getInt("Mode"), nbt.getInt("ColorSource"), nbt.getInt("Custom"), nbt.getInt("Line"), nbt.getInt("TextColor"), nbt.getString("Text"), nbt.getInt("DisplayMode"), nbt.getInt("Align"), nbt.getInt("FitMode"), nbt.contains("Caps") ? nbt.getInt("Caps") : defaultCaps, nbt.getLong("StationId"), nbt.getInt("StationColor"), nbt.getLong("LineId"))).normalized();
   }
}
