package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.ui.LtedUi;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class RopeFenceConfigScreen extends Screen {
   private static final int W = 320;
   private static final int H = 288;
   private static final int TEXT_WHITE = -1;
   private static final int TEXT_GRAY = -5592406;
   private static final int TEXT_WARN = -21931;
   private static final int TEXT_OK = -7807608;
   private final RopeConfig config;
   private EditBox widthField;
   private EditBox heightField;
   private EditBox spacingField;
   private EditBox sagField;
   private EditBox urlField;
   private Button lockButton;
   private Button clearIconButton;
   private String hint = "";
   private boolean updatingFields = false;
   private String aspectAppliedUrl = "";
   private GuiEventListener lastFocused;

   public RopeFenceConfigScreen(RopeConfig config) {
      super(Component.literal("\u7ef3\u7d22\u81ea\u5b9a\u4e49"));
      RopeConfig copy = config == null ? new RopeConfig() : config.copy();
      copy.clamp();
      this.config = copy;
      this.aspectAppliedUrl = this.config.iconUrl;
   }

   protected void init() {
      int left = this.width / 2 - 160;
      int top = this.height / 2 - 144;
      this.addRenderableWidget(Button.builder(Component.literal("\u9009\u62e9\u989c\u8272\u2026"), (b) -> this.minecraft.setScreen(new ColorPickerScreen(this, "\u7ef3\u7d22\u989c\u8272", this.config.color, (rgb) -> {
            this.config.color = rgb & 16777215;
            this.minecraft.setScreen(this);
         }))).bounds(left + 200, top + 26, 110, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("\u9009\u62e9\u56fe\u6807\u2026"), (b) -> this.minecraft.setScreen(new RopeIconPickScreen(this, (picked) -> {
            if (picked == null) {
               this.config.icon = "";
               this.config.iconUrl = "";
               if (this.urlField != null) {
                  this.rewrite(this.urlField, "");
               }
            } else {
               this.config.icon = picked.toString();
               this.config.iconUrl = "";
               if (this.urlField != null) {
                  this.rewrite(this.urlField, "");
               }

               this.aspectAppliedUrl = "";
               double aspect = RopeIconCache.pixelAspect(picked);
               this.config.iconHeight = 0.1D;
               this.config.iconWidth = clampSize(0.1D * aspect);
               this.rewrite(this.heightField, fmt(this.config.iconHeight));
            }

            this.hint = "";
            this.minecraft.setScreen(this);
         }))).bounds(left + 10, top + 72, 120, 20).build());
      this.clearIconButton = Button.builder(Component.literal("\u6e05\u9664"), (b) -> {
         this.config.icon = "";
         this.config.iconUrl = "";
         this.aspectAppliedUrl = "";
         if (this.urlField != null) {
            this.rewrite(this.urlField, "");
         }

         this.hint = "";
         this.refreshWidgets();
      }).bounds(left + 260, top + 72, 50, 20).build();
      this.addRenderableWidget(this.clearIconButton);
      this.urlField = new EditBox(this.font, left + 62, top + 95, 154, 20, Component.literal("\u56fe\u5e8a URL"));
      this.urlField.setMaxLength(2048);
      this.urlField.setHint(Component.literal("https://\u2026/icon.png \u6216 .gif"));
      this.urlField.setValue(this.config.iconUrl == null ? "" : this.config.iconUrl);
      this.addRenderableWidget(this.urlField);
      this.addRenderableWidget(Button.builder(Component.literal("\u8fde\u63a5\u56fe\u5e8a"), (b) -> this.onUrlApply()).bounds(left + 220, top + 95, 90, 20).build());
      this.widthField = new EditBox(this.font, left + 32, top + 136, 46, 20, Component.literal("\u5bbd"));
      this.widthField.setMaxLength(16);
      this.widthField.setValue(fmt(this.config.iconWidth));
      this.widthField.setResponder((s) -> this.onSizeEdited(true, s));
      this.addRenderableWidget(this.widthField);
      this.heightField = new EditBox(this.font, left + 106, top + 136, 46, 20, Component.literal("\u9ad8"));
      this.heightField.setMaxLength(16);
      this.heightField.setValue(fmt(this.config.iconHeight));
      this.heightField.setResponder((s) -> this.onSizeEdited(false, s));
      this.addRenderableWidget(this.heightField);
      this.lockButton = Button.builder(this.lockLabel(), (b) -> {
         this.config.lockAspect = !this.config.lockAspect;
         if (this.config.lockAspect) {
            this.onSizeEdited(true, fmt(this.config.iconWidth));
         }

         this.refreshWidgets();
      }).bounds(left + 164, top + 136, 146, 20).build();
      this.addRenderableWidget(this.lockButton);
      this.spacingField = new EditBox(this.font, left + 42, top + 164, 50, 20, Component.literal("\u95f4\u8ddd"));
      this.spacingField.setMaxLength(16);
      this.spacingField.setValue(fmt(this.config.spacing));
      this.spacingField.setResponder(this::onSpacingEdited);
      this.addRenderableWidget(this.spacingField);
      this.sagField = new EditBox(this.font, left + 42, top + 212, 50, 20, Component.literal("\u4e0b\u5782"));
      this.sagField.setMaxLength(16);
      this.sagField.setValue(fmt(this.config.sag));
      this.sagField.setResponder(this::onSagEdited);
      this.addRenderableWidget(this.sagField);
      this.addRenderableWidget(Button.builder(Component.literal("\u53d6\u6d88"), (b) -> this.cancelAndClose()).bounds(left + 87, top + 256, 145, 20).build());
      if (!this.config.iconUrl.isEmpty()) {
         RopeIconCache.requestUrl(this.config.iconUrl);
      }

      this.refreshWidgets();
   }

   private Component lockLabel() {
      return Component.literal("\u9501\u5b9a\u6bd4\u4f8b\uff1a" + (this.config.lockAspect ? "\u5f00" : "\u5173"));
   }

   private void refreshWidgets() {
      if (this.lockButton != null) {
         this.lockButton.setMessage(this.lockLabel());
      }

      if (this.clearIconButton != null) {
         this.clearIconButton.active = !this.config.icon.isEmpty() || !this.config.iconUrl.isEmpty();
      }

   }

   private void onUrlApply() {
      String raw = this.urlField == null ? "" : this.urlField.getValue().trim();
      if (raw.isEmpty()) {
         this.config.iconUrl = "";
         this.hint = "\u5df2\u6e05\u7a7a\u7f51\u7edc\u56fe\u5e8a\u94fe\u63a5";
         this.refreshWidgets();
      } else if (!RopeConfig.isHttpUrl(raw)) {
         this.hint = "\u53ea\u652f\u6301 http:// \u6216 https:// \u56fe\u7247\u94fe\u63a5\uff08png / jpg / gif\uff09";
      } else {
         String url = raw;
         if (raw.length() > 2048) {
            url = raw.substring(0, 2048);
            this.rewrite(this.urlField, url);
         }

         for(int i = 0; i < url.length(); ++i) {
            char c = url.charAt(i);
            if (c <= ' ' || c == 127) {
               this.hint = "\u94fe\u63a5\u91cc\u4e0d\u80fd\u6709\u7a7a\u683c\u6216\u63a7\u5236\u5b57\u7b26";
               return;
            }
         }

         this.config.iconUrl = url;
         this.config.icon = "";
         this.config.iconWidth = 0.1D;
         this.aspectAppliedUrl = "";
         this.hint = "";
         RopeIconCache.requestUrl(url);
         this.refreshWidgets();
      }
   }

   private void onSizeEdited(boolean widthEdited, String raw) {
      if (!this.updatingFields) {
         double fallback = widthEdited ? this.config.iconWidth : this.config.iconHeight;
         double parsed = parse(raw, fallback);
         if (Double.isFinite(parsed)) {
            if (!(parsed < 0.05D)) {
               double w;
               double h;
               if (widthEdited) {
                  w = parsed;
                  h = this.config.iconHeight;
                  if (this.config.lockAspect) {
                     double aspect = this.aspectOfIcon();
                     h = parsed / aspect;
                  }
               } else {
                  h = parsed;
                  w = this.config.iconWidth;
                  if (this.config.lockAspect) {
                     double aspect = this.aspectOfIcon();
                     w = parsed * aspect;
                  }
               }

               this.config.iconWidth = w;
               this.config.iconHeight = h;
               if (widthEdited && this.config.lockAspect) {
                  this.rewrite(this.heightField, fmt(h));
               } else if (!widthEdited && this.config.lockAspect) {
                  this.rewrite(this.widthField, fmt(w));
               }

            }
         }
      }
   }

   private void onSpacingEdited(String raw) {
      if (!this.updatingFields) {
         double parsed = parse(raw, this.config.spacing);
         if (Double.isFinite(parsed)) {
            if (!(parsed < 0.0D)) {
               this.config.spacing = parsed;
            }
         }
      }
   }

   private void onSagEdited(String raw) {
      if (!this.updatingFields) {
         double parsed = parse(raw, this.config.sag);
         if (Double.isFinite(parsed)) {
            if (!(parsed < 0.0D)) {
               this.config.sag = parsed;
            }
         }
      }
   }

   private void clampAndRewrite() {
      double ow = this.config.iconWidth;
      double oh = this.config.iconHeight;
      double os = this.config.spacing;
      double og = this.config.sag;
      this.config.clamp();
      this.rewrite(this.widthField, fmt(this.config.iconWidth));
      this.rewrite(this.heightField, fmt(this.config.iconHeight));
      this.rewrite(this.spacingField, fmt(this.config.spacing));
      this.rewrite(this.sagField, fmt(this.config.sag));
      if (this.config.iconWidth == ow && this.config.iconHeight == oh) {
         if (this.config.spacing != os) {
            this.hint = "\u95f4\u8ddd\u8303\u56f4\u4e3a 0\u201350 \u683c\uff0c\u5df2\u81ea\u52a8\u9650\u5236";
         } else if (this.config.sag != og) {
            this.hint = "\u4e0b\u5782\u8303\u56f4\u4e3a 0\u201310 \u683c\uff0c\u5df2\u81ea\u52a8\u9650\u5236";
         }
      } else {
         this.hint = "\u5bbd / \u9ad8\u4e0a\u9650\u4e3a 50 \u683c\uff0c\u5df2\u81ea\u52a8\u9650\u5236";
      }

   }

   public void tick() {
      super.tick();
      GuiEventListener focused = this.getFocused();
      if (focused != this.lastFocused) {
         if (this.lastFocused != null) {
            this.clampAndRewrite();
         }

         this.lastFocused = focused;
      }

   }

   private void rewrite(EditBox field, String text) {
      if (field != null && !text.equals(field.getValue())) {
         this.updatingFields = true;
         int cursor = field.getCursorPosition();
         field.setValue(text);
         field.moveCursorTo(Math.min(cursor, text.length()));
         this.updatingFields = false;
      }
   }

   private double aspectOfIcon() {
      String source = RopeIconCache.sourceOf(this.config);
      if (source.isEmpty()) {
         return 1.0D;
      } else {
         double aspect = RopeIconCache.pixelAspect(source);
         return aspect > 0.0D && Double.isFinite(aspect) ? aspect : 1.0D;
      }
   }

   private static double clampSize(double value) {
      return Math.max(0.05D, Math.min(50.0D, value));
   }

   private static double parse(String raw, double fallback) {
      if (raw != null && !raw.isBlank()) {
         try {
            double v = Double.parseDouble(raw.trim());
            return Double.isFinite(v) ? v : Double.NaN;
         } catch (NumberFormatException var5) {
            return Double.NaN;
         }
      } else {
         return Double.NaN;
      }
   }

   private static String fmt(double value) {
      if (Math.abs(value - Math.rint(value)) < 1.0E-6D) {
         return String.format(Locale.ROOT, "%d", (long)Math.rint(value));
      } else {
         String s = String.format(Locale.ROOT, "%.2f", value);

         int end;
         for(end = s.length(); end > 0 && s.charAt(end - 1) == '0'; --end) {
         }

         if (end > 0 && s.charAt(end - 1) == '.') {
            --end;
         }

         return s.substring(0, end);
      }
   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      LtedUi.overlay(context, this.width, this.height);
      int left = this.width / 2 - 160;
      int top = this.height / 2 - 144;
      LtedUi.panel(context, left, top, 320, 288);
      context.drawCenteredString(this.font, this.title, this.width / 2, top + 8, -1);
      String url = this.config.iconUrl;
      if (!url.isEmpty() && !url.equals(this.aspectAppliedUrl) && RopeIconCache.urlReady(url)) {
         this.aspectAppliedUrl = url;
         if (this.config.lockAspect) {
            double aspect = RopeIconCache.pixelAspect(url);
            if (aspect > 0.0D && Double.isFinite(aspect)) {
               this.config.iconHeight = clampSize(this.config.iconWidth / aspect);
               this.rewrite(this.heightField, fmt(this.config.iconHeight));
            }
         }
      }

      context.drawString(this.font, "\u989c\u8272", left + 10, top + 31, -5592406, false);
      context.fill(left + 39, top + 26, left + 57, top + 44, -10066330);
      context.fill(left + 40, top + 27, left + 56, top + 43, -16777216 | this.config.color);
      context.drawString(this.font, String.format(Locale.ROOT, "#%06X", this.config.color & 16777215), left + 64, top + 31, -1, false);
      context.fill(left + 10, top + 52, left + 320 - 10, top + 53, -10066330);
      context.drawString(this.font, "\u81ea\u5b9a\u4e49\u56fe\u6807", left + 10, top + 59, -5592406, false);
      String source = RopeIconCache.sourceOf(this.config);
      String iconName = source.isEmpty() ? "\u65e0\uff08\u4ec5\u989c\u8272\u5e26\uff09" : RopeIconCache.displayName(source);
      String trimmed = this.font.plainSubstrByWidth(iconName, 126);
      context.drawString(this.font, trimmed, left + 134, top + 78, source.isEmpty() ? -5592406 : -1, false);
      context.drawString(this.font, "\u7f51\u7edc\u56fe\u5e8a", left + 10, top + 101, -5592406, false);
      if (url.isEmpty()) {
         context.drawString(this.font, "\u53ef\u586b http(s) \u56fe\u7247\u94fe\u63a5\uff08png / jpg / gif \u542b\u52a8\u56fe\uff09", left + 10, top + 120, -8947849, false);
      } else {
         String status = RopeIconCache.statusText(url);
         String shown = status.isEmpty() ? "\u5c1a\u672a\u8fde\u63a5\u56fe\u5e8a" : status;
         int color = RopeIconCache.urlReady(url) ? -7807608 : (shown.startsWith("\u8fde\u63a5\u5931\u8d25") ? -21931 : -5592406);
         context.drawString(this.font, this.font.plainSubstrByWidth(shown, 300), left + 10, top + 120, color, false);
      }

      context.drawString(this.font, "\u5bbd", left + 10, top + 142, -5592406, false);
      context.drawString(this.font, "\u9ad8", left + 88, top + 142, -5592406, false);
      context.drawString(this.font, "\u95f4\u8ddd", left + 10, top + 170, -5592406, false);
      context.drawString(this.font, "\u683c\uff08\u4e24\u56fe\u6807\u4e4b\u95f4\u7a7a\u767d\uff0c0\u201350\uff09", left + 100, top + 170, -5592406, false);
      context.fill(left + 10, top + 192, left + 320 - 10, top + 193, -10066330);
      context.drawString(this.font, "\u4e0b\u5782", left + 10, top + 199, -5592406, false);
      context.drawString(this.font, "\u683c\uff080 = \u65e0\u4e0b\u5782\uff0c0\u201310\uff09", left + 100, top + 218, -5592406, false);
      if (!this.hint.isEmpty()) {
         context.drawString(this.font, this.font.plainSubstrByWidth(this.hint, 300), left + 10, top + 240, -21931, false);
      }

      super.render(context, mouseX, mouseY, delta);
   }

   public void onClose() {
      this.clampAndRewrite();
      this.config.clamp();
      RopeConfigClient.save(this.config);
      super.onClose();
   }

   private void cancelAndClose() {
      super.onClose();
   }

   public boolean isPauseScreen() {
      return false;
   }
}
