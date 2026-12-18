package dev.js.mtrheadlight;

import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.ui.LtedUi;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class ColorPickerScreen extends Screen {
   private static final int PAD = 12;
   private static final int SV_MAX = 120;
   private static final int SV_MIN = 48;
   private static final int HUE_W = 60;
   private static final int HUE_GAP = 8;
   private static final int COL_GAP = 14;
   private static final int COL_W = 90;
   private static final int LABEL_W = 18;
   private static final int FIELD_W = 66;
   private static final int FIELD_H = 16;
   private static final int PREVIEW_H = 16;
   private static final int BTN_H = 20;
   private static final int BTN_W = 70;
   private static final int RESET_W = 60;
   private static final int TITLE_H = 26;
   private static final int ERR_H = 10;
   private static final int FIXED_W = 196;
   private static final int FIXED_H = 118;
   private static final int SOURCE_H = 42;
   private static final int COLOR_WHITE = -1;
   private static final int COLOR_BLACK = -16777216;
   private static final int COLOR_RED = -43691;
   private final Screen parentScreen;
   private final IntConsumer onDone;
   private final int initialRgb;
   private final boolean hasSourceRow;
   private final int initialSource;
   private int stationRgb;
   private int lineRgb;
   private long stationId;
   private long lineId;
   private long initialStationId;
   private long initialLineId;
   private final ColorPickerScreen.AppearanceDone onDoneWithSource;
   private final List<Button> sourceButtons = new ArrayList();
   private int source;
   private int customRgb;
   private int sourceLabelY;
   private int selected;
   private float hue;
   private float sat;
   private float bright;
   private int panelX;
   private int panelY;
   private int panelW;
   private int panelH;
   private int svX;
   private int svY;
   private int svW;
   private int svH;
   private int hueX;
   private int hueY;
   private int colX;
   private int hexY;
   private int redY;
   private int greenY;
   private int blueY;
   private int resetX;
   private int resetY;
   private int previewX;
   private int previewY;
   private int previewW;
   private int errorY;
   private int buttonY;
   private EditBox hexField;
   private EditBox redField;
   private EditBox greenField;
   private EditBox blueField;
   private boolean hexInvalid;
   private boolean rgbInvalid;
   private boolean syncing;
   private ColorPickerScreen.Drag dragging = ColorPickerScreen.Drag.NONE;

   static MutableComponent tr(String key, Object... args) {
      return Component.translatable(key, args);
   }

   public ColorPickerScreen(Screen parentScreen, String label, int initialRgb, IntConsumer onDone) {
      super(tr("color.title", label));
      this.parentScreen = parentScreen;
      this.onDone = onDone;
      this.initialRgb = initialRgb & 16777215;
      this.selected = this.initialRgb;
      this.hasSourceRow = false;
      this.initialSource = 2;
      this.source = 2;
      this.customRgb = this.initialRgb;
      this.stationRgb = this.initialRgb;
      this.lineRgb = this.initialRgb;
      this.stationId = 0L;
      this.lineId = 0L;
      this.initialStationId = 0L;
      this.initialLineId = 0L;
      this.onDoneWithSource = null;
      this.syncHsvFromRgb(this.selected);
   }

   public ColorPickerScreen(Screen parentScreen, String label, int initialRgb, int initialSource, int stationRgb, int lineRgb, long stationId, long lineId, ColorPickerScreen.AppearanceDone onDone) {
      super(tr("color.title", label));
      this.parentScreen = parentScreen;
      this.onDone = null;
      this.hasSourceRow = true;
      this.initialSource = clampInt(initialSource, 0, 2);
      this.source = this.initialSource;
      this.stationRgb = stationRgb & 16777215;
      this.lineRgb = lineRgb & 16777215;
      this.stationId = stationId;
      this.lineId = lineId;
      this.initialStationId = stationId;
      this.initialLineId = lineId;
      this.onDoneWithSource = onDone;
      this.customRgb = initialRgb & 16777215;
      int shown = this.initialSource == 0 ? this.stationRgb : (this.initialSource == 1 ? this.lineRgb : this.customRgb);
      this.initialRgb = shown;
      this.selected = shown;
      this.syncHsvFromRgb(this.selected);
   }

   private static int clampInt(int value, int min, int max) {
      return Math.max(min, Math.min(max, value));
   }

   private static float clamp01(float value) {
      return Math.max(0.0F, Math.min(1.0F, value));
   }

   private void syncHsvFromRgb(int rgb) {
      float[] hsb = Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (float[])null);
      this.hue = hsb[0];
      this.sat = hsb[1];
      this.bright = hsb[2];
   }

   private int rgbFromHsv() {
      return Color.HSBtoRGB(this.hue, this.sat, this.bright) & 16777215;
   }

   protected void init() {
      int srcH = this.hasSourceRow ? 42 : 0;
      this.svW = clampInt(this.width - 16 - 196, 60, 120);
      this.svH = clampInt(this.height - 118 - srcH, 48, 120);
      this.panelW = 196 + this.svW;
      this.panelH = 26 + srcH + this.svH + 10 + 16 + 6 + 10 + 8;
      int blockH = this.panelH + 10 + 20;
      this.panelX = (this.width - this.panelW) / 2;
      this.panelY = Math.max(4, (this.height - blockH) / 2);
      int contentTop = this.panelY + 26 + srcH;
      this.svX = this.panelX + 12;
      this.svY = contentTop;
      this.hueX = this.svX + this.svW + 8;
      this.hueY = contentTop;
      this.colX = this.hueX + 60 + 14;
      this.hexY = contentTop + 1;
      this.redY = contentTop + 24;
      this.greenY = contentTop + 42;
      this.blueY = contentTop + 60;
      this.resetX = this.colX + 12;
      this.resetY = contentTop + 82;
      this.previewX = this.svX;
      this.previewY = contentTop + this.svH + 10;
      this.previewW = this.svW + 8 + 60;
      this.errorY = this.previewY + 16 + 4;
      this.buttonY = this.panelY + this.panelH + 10;
      this.hexField = new EditBox(this.font, this.colX + 18, this.hexY, 66, 16, tr("color.hex"));
      this.hexField.setMaxLength(7);
      this.hexField.setFilter((text) -> text.matches("#?[0-9a-fA-F]{0,6}"));
      this.hexField.setValue(DecorConfig.formatColor(this.selected));
      this.hexField.setResponder(this::onHexChanged);
      this.addRenderableWidget(this.hexField);
      this.redField = this.makeChannelField(this.redY, this.selected >> 16 & 255);
      this.greenField = this.makeChannelField(this.greenY, this.selected >> 8 & 255);
      this.blueField = this.makeChannelField(this.blueY, this.selected & 255);
      this.addRenderableWidget(Button.builder(tr("color.reset"), (buttonx) -> this.resetToInitial()).bounds(this.resetX, this.resetY, 60, 20).build());
      this.sourceButtons.clear();
      this.sourceLabelY = this.panelY + 26 + 1;
      if (this.hasSourceRow) {
         int total = this.panelW - 24;
         int bw = Math.max(40, (total - 16) / 3);
         int by = this.panelY + 26 + 13;
         String[] keys = new String[]{"color.source.station", "color.source.line", "color.source.custom"};

         for(int i = 0; i < 3; ++i) {
            int value = i;
            Button button = Button.builder(tr(keys[i]), (b) -> this.selectSource(value)).bounds(this.panelX + 12 + i * (bw + 8), by, bw, 20).build();
            this.sourceButtons.add(button);
            this.addRenderableWidget(button);
         }
      }

      int bx = (this.width - 70) / 2;
      this.addRenderableWidget(Button.builder(tr("btn.cancel"), (buttonx) -> this.onClose()).bounds(bx, this.buttonY, 70, 20).build());
      this.refreshSourceButtons();
   }

   private void selectSource(int value) {
      if (!this.hasSourceRow) {
         this.source = clampInt(value, 0, 2);
         this.applySelected(value == 0 ? this.stationRgb : (value == 1 ? this.lineRgb : this.customRgb));
         this.refreshSourceButtons();
      } else if (value != 0 && value != 1) {
         this.source = 2;
         this.applySelected(this.customRgb);
         this.refreshSourceButtons();
      } else {
         boolean station = value == 0;
         if (this.minecraft != null) {
            this.minecraft.setScreen(new ColorTargetSelectScreen(this, station, station ? this.stationId : this.lineId, (id, color) -> {
               if (station) {
                  this.stationId = id;
                  this.stationRgb = color & 16777215;
               } else {
                  this.lineId = id;
                  this.lineRgb = color & 16777215;
               }

               this.source = value;
               this.applySelected(color);
               this.refreshSourceButtons();
            }));
         }

      }
   }

   private void applySelected(int rgb) {
      this.selected = rgb & 16777215;
      this.hexInvalid = false;
      this.rgbInvalid = false;
      this.syncHsvFromRgb(this.selected);
      this.pushFields(true, true);
   }

   private void markCustom() {
      if (this.hasSourceRow) {
         this.customRgb = this.selected & 16777215;
         if (this.source != 2) {
            this.source = 2;
            this.refreshSourceButtons();
         }

      }
   }

   private void refreshSourceButtons() {
      String[] keys = new String[]{"color.source.station", "color.source.line", "color.source.custom"};

      for(int i = 0; i < this.sourceButtons.size(); ++i) {
         ((Button)this.sourceButtons.get(i)).setMessage(Component.literal(this.source == i ? "\u25b6 " : "").append(tr(keys[i])));
      }

   }

   private EditBox makeChannelField(int y, int value) {
      EditBox field = new EditBox(this.font, this.colX + 18, y, 66, 16, Component.literal("RGB"));
      field.setMaxLength(3);
      field.setFilter((text) -> text.matches("[0-9]{0,3}"));
      field.setValue(Integer.toString(value));
      field.setResponder((text) -> this.onRgbChanged());
      this.addRenderableWidget(field);
      return field;
   }

   static Integer parseHex(String text) {
      if (text == null) {
         return null;
      } else {
         String s = text.trim();
         if (s.startsWith("#")) {
            s = s.substring(1);
         }

         if (s.length() != 6) {
            return null;
         } else {
            try {
               return Integer.parseInt(s, 16) & 16777215;
            } catch (NumberFormatException var3) {
               return null;
            }
         }
      }
   }

   private static int parseChannel(String text) {
      if (text == null) {
         return -1;
      } else {
         String s = text.trim();
         if (!s.isEmpty() && s.length() <= 3) {
            try {
               int value = Integer.parseInt(s);
               return value >= 0 && value <= 255 ? value : -1;
            } catch (NumberFormatException var3) {
               return -1;
            }
         } else {
            return -1;
         }
      }
   }

   private int rgbFromFields() {
      int r = parseChannel(this.redField == null ? null : this.redField.getValue());
      int g = parseChannel(this.greenField == null ? null : this.greenField.getValue());
      int b = parseChannel(this.blueField == null ? null : this.blueField.getValue());
      return r >= 0 && g >= 0 && b >= 0 ? r << 16 | g << 8 | b : -1;
   }

   private void pushFields(boolean hex, boolean rgb) {
      this.syncing = true;

      try {
         if (hex && this.hexField != null) {
            this.hexField.setValue(DecorConfig.formatColor(this.selected));
         }

         if (rgb && this.redField != null) {
            this.redField.setValue(Integer.toString(this.selected >> 16 & 255));
            this.greenField.setValue(Integer.toString(this.selected >> 8 & 255));
            this.blueField.setValue(Integer.toString(this.selected & 255));
         }
      } finally {
         this.syncing = false;
      }

   }

   private void onHexChanged(String text) {
      if (!this.syncing) {
         Integer rgb = parseHex(text);
         if (rgb != null) {
            this.selected = rgb;
            this.hexInvalid = false;
            this.rgbInvalid = false;
            this.syncHsvFromRgb(this.selected);
            this.pushFields(false, true);
            this.markCustom();
         } else {
            this.hexInvalid = text != null && text.length() >= 7;
         }

      }
   }

   private void onRgbChanged() {
      if (!this.syncing) {
         int rgb = this.rgbFromFields();
         if (rgb >= 0) {
            this.selected = rgb;
            this.hexInvalid = false;
            this.rgbInvalid = false;
            this.syncHsvFromRgb(this.selected);
            this.pushFields(true, false);
            this.markCustom();
         } else {
            this.rgbInvalid = isChannelOutOfRange(this.redField) || isChannelOutOfRange(this.greenField) || isChannelOutOfRange(this.blueField);
         }

      }
   }

   private static boolean isChannelOutOfRange(EditBox field) {
      if (field == null) {
         return false;
      } else {
         String s = field.getValue().trim();
         if (s.isEmpty()) {
            return false;
         } else {
            return parseChannel(s) < 0;
         }
      }
   }

   private boolean applyFocused() {
      if (this.hexField != null && this.hexField.isFocused()) {
         Integer rgb = parseHex(this.hexField.getValue());
         if (rgb == null) {
            this.hexInvalid = true;
            return false;
         } else {
            this.selected = rgb;
            this.hexInvalid = false;
            this.rgbInvalid = false;
            this.syncHsvFromRgb(this.selected);
            this.pushFields(true, true);
            return true;
         }
      } else {
         int rgb = this.rgbFromFields();
         if (rgb < 0) {
            this.rgbInvalid = true;
            return false;
         } else {
            this.selected = rgb;
            this.hexInvalid = false;
            this.rgbInvalid = false;
            this.syncHsvFromRgb(this.selected);
            this.pushFields(true, true);
            return true;
         }
      }
   }

   private void complete() {
      if (this.hasSourceRow) {
         if (this.source == 0) {
            this.selected = this.stationRgb;
         } else if (this.source == 1) {
            this.selected = this.lineRgb;
         } else {
            Integer hexRgb = this.hexField == null ? null : parseHex(this.hexField.getValue());
            int rgb = this.rgbFromFields();
            this.hexInvalid = hexRgb == null;
            this.rgbInvalid = rgb < 0;
            if (this.hexInvalid || this.rgbInvalid) {
               return;
            }

            this.selected = this.hexField.isFocused() && hexRgb != null ? hexRgb : rgb;
         }

         if (this.onDoneWithSource != null) {
            this.onDoneWithSource.accept(this.source, this.selected & 16777215, this.stationId, this.stationRgb, this.lineId, this.lineRgb);
         }

         this.onClose();
      } else {
         Integer hexRgb = this.hexField == null ? null : parseHex(this.hexField.getValue());
         int rgb = this.rgbFromFields();
         this.hexInvalid = hexRgb == null;
         this.rgbInvalid = rgb < 0;
         if (!this.hexInvalid && !this.rgbInvalid) {
            this.selected = this.hexField.isFocused() && hexRgb != null ? hexRgb : rgb;
            if (this.onDone != null) {
               this.onDone.accept(this.selected & 16777215);
            }

            this.onClose();
         }
      }
   }

   private void resetToInitial() {
      this.selected = this.initialRgb;
      if (this.hasSourceRow) {
         this.source = this.initialSource;
         this.refreshSourceButtons();
         this.selected = this.source == 0 ? this.stationRgb : (this.source == 1 ? this.lineRgb : this.customRgb);
      }

      this.hexInvalid = false;
      this.rgbInvalid = false;
      this.syncHsvFromRgb(this.selected);
      this.pushFields(true, true);
   }

   private void updateFromSv(double mouseX, double mouseY) {
      this.sat = clamp01((float)((mouseX - (double)this.svX) / (double)Math.max(1, this.svW - 1)));
      this.bright = 1.0F - clamp01((float)((mouseY - (double)this.svY) / (double)Math.max(1, this.svH - 1)));
      this.selected = this.rgbFromHsv();
      this.hexInvalid = false;
      this.rgbInvalid = false;
      this.pushFields(true, true);
      this.markCustom();
   }

   private void updateFromHue(double mouseY) {
      this.hue = clamp01((float)((mouseY - (double)this.hueY) / (double)Math.max(1, this.svH - 1)));
      this.selected = this.rgbFromHsv();
      this.hexInvalid = false;
      this.rgbInvalid = false;
      this.pushFields(true, true);
      this.markCustom();
   }

   private static boolean inRect(double x, double y, int rx, int ry, int rw, int rh) {
      return x >= (double)rx && x < (double)(rx + rw) && y >= (double)ry && y < (double)(ry + rh);
   }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0 && this.svW > 0) {
         if (inRect(mouseX, mouseY, this.svX, this.svY, this.svW, this.svH)) {
            this.dragging = ColorPickerScreen.Drag.SV;
            this.updateFromSv(mouseX, mouseY);
            return true;
         }

         if (inRect(mouseX, mouseY, this.hueX, this.hueY, 60, this.svH)) {
            this.dragging = ColorPickerScreen.Drag.HUE;
            this.updateFromHue(mouseY);
            return true;
         }
      }

      return super.mouseClicked(mouseX, mouseY, button);
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
      if (this.dragging == ColorPickerScreen.Drag.SV) {
         this.updateFromSv(mouseX, mouseY);
         return true;
      } else if (this.dragging == ColorPickerScreen.Drag.HUE) {
         this.updateFromHue(mouseY);
         return true;
      } else {
         return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
      }
   }

   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (this.dragging != ColorPickerScreen.Drag.NONE) {
         this.dragging = ColorPickerScreen.Drag.NONE;
         return true;
      } else {
         return super.mouseReleased(mouseX, mouseY, button);
      }
   }

   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (keyCode == 256) {
         this.complete();
         return true;
      } else {
         boolean enter = keyCode == 257 || keyCode == 335;
         if (!enter || (this.hexField == null || !this.hexField.isFocused()) && (this.redField == null || !this.redField.isFocused()) && (this.greenField == null || !this.greenField.isFocused()) && (this.blueField == null || !this.blueField.isFocused())) {
            return super.keyPressed(keyCode, scanCode, modifiers);
         } else {
            this.applyFocused();
            return true;
         }
      }
   }

   private void drawCentered(GuiGraphics context, Component text, int cx, int y, int color) {
      context.drawCenteredString(this.font, text, cx, y, color);
   }

   private static int luminance(int rgb) {
      return ((rgb >> 16 & 255) * 299 + (rgb >> 8 & 255) * 587 + (rgb & 255) * 114) / 1000;
   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      LtedUi.overlay(context, this.width, this.height);
      LtedUi.panel(context, this.panelX, this.panelY, this.panelW, this.panelH);
      this.drawCentered(context, this.title, this.panelX + this.panelW / 2, this.panelY + 8, -1);
      LtedUi.divider(context, this.panelX + 8, this.panelY + 26 - 6, this.panelW - 16);
      if (this.hasSourceRow) {
         context.drawString(this.font, tr("color.source"), this.panelX + 12, this.sourceLabelY, -1);
      }

      for(int x = 0; x < this.svW; ++x) {
         float s = this.svW <= 1 ? 0.0F : (float)x / (float)(this.svW - 1);
         int top = -16777216 | Color.HSBtoRGB(this.hue, s, 1.0F) & 16777215;
         context.fillGradient(this.svX + x, this.svY, this.svX + x + 1, this.svY + this.svH, top, -16777216);
      }

      for(int i = 0; i < 6; ++i) {
         int y0 = this.hueY + this.svH * i / 6;
         int y1 = this.hueY + this.svH * (i + 1) / 6;
         int c0 = -16777216 | Color.HSBtoRGB((float)i / 6.0F, 1.0F, 1.0F) & 16777215;
         int c1 = -16777216 | Color.HSBtoRGB((float)(i + 1) / 6.0F, 1.0F, 1.0F) & 16777215;
         context.fillGradient(this.hueX, y0, this.hueX + 60, y1, c0, c1);
      }

      int svMx = this.svX + Math.round(this.sat * (float)(this.svW - 1));
      int svMy = this.svY + Math.round((1.0F - this.bright) * (float)(this.svH - 1));
      context.fill(svMx - 3, svMy - 3, svMx + 4, svMy + 4, -16777216);
      context.fill(svMx - 2, svMy - 2, svMx + 3, svMy + 3, -1);
      int hy = this.hueY + Math.round(this.hue * (float)(this.svH - 1));
      context.fill(this.hueX, hy - 2, this.hueX + 60, hy + 3, -16777216);
      context.fill(this.hueX, hy, this.hueX + 60, hy + 1, -1);
      int rgb = this.selected & 16777215;
      context.fill(this.previewX - 1, this.previewY - 1, this.previewX + this.previewW + 1, this.previewY + 16 + 1, -16777216);
      context.fill(this.previewX, this.previewY, this.previewX + this.previewW, this.previewY + 16, -16777216 | rgb);
      this.drawCentered(context, Component.literal(DecorConfig.formatColor(rgb)), this.previewX + this.previewW / 2, this.previewY + 4, luminance(rgb) > 140 ? -15724528 : -1);
      int labelDy = 4;
      context.drawString(this.font, tr("color.hex"), this.colX, this.hexY + 4, -1);
      context.drawString(this.font, tr("color.red"), this.colX, this.redY + 4, -1);
      context.drawString(this.font, tr("color.green"), this.colX, this.greenY + 4, -1);
      context.drawString(this.font, tr("color.blue"), this.colX, this.blueY + 4, -1);
      super.render(context, mouseX, mouseY, delta);
      if (this.hexInvalid) {
         this.drawCentered(context, tr("color.hexInvalid"), this.panelX + this.panelW / 2, this.errorY, -43691);
      } else if (this.rgbInvalid) {
         this.drawCentered(context, tr("color.rgbInvalid"), this.panelX + this.panelW / 2, this.errorY, -43691);
      }

   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parentScreen);
      }

   }

   public interface AppearanceDone {
      void accept(int var1, int var2, long var3, int var5, long var6, int var8);
   }

   private static enum Drag {
      NONE,
      SV,
      HUE;
   }
}
