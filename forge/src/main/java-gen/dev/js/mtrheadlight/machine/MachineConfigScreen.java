package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.pole.PoleColors;
import dev.js.mtrheadlight.ui.LtedUi;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Net;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

public final class MachineConfigScreen extends Screen {
   private static final int CONTENT_W = 240;
   private static final int PANEL_W = 260;
   private static final int BTN_H = 20;
   private static final int COL3 = 76;
   private static final int GAP = 6;
   private static final int COL2 = 158;
   private final BlockPos pos;
   private final List<RouteChoice> routes;
   private final Screen returnTo;
   private final Consumer<MachineConfig> virtualSave;
   private final int kind;
   private final boolean configured;
   private boolean locked;
   private int btnH = 20;
   private MachineConfig config;
   private final List<Button> modeButtons = new ArrayList();
   private final List<Button> displayButtons = new ArrayList();
   private final List<Button> fitButtons = new ArrayList();
   private final List<Button> alignButtons = new ArrayList();
   private Button textColorButton;
   private Button appearanceButton;
   private EditBox textField;
   private int contentX;
   private int panelX;
   private int panelY;
   private int panelH = 274;
   private int modeLabelY;
   private int textLabelY;
   private int layoutLabelY;
   private int appearanceLabelY;
   private int textColorRowY = -1;
   private int appearanceRowY = -1;

   public MachineConfigScreen(BlockPos pos, MachineConfig config, int kind, boolean configured) {
      super(Component.literal("\u552e\u7968\u673a\u914d\u7f6e"));
      this.pos = pos;
      this.config = config;
      this.routes = List.of();
      this.returnTo = null;
      this.virtualSave = null;
      this.kind = kind;
      this.configured = configured;
   }

   public MachineConfigScreen(Screen returnTo, MachineConfig config, Consumer<MachineConfig> save) {
      super(Component.literal("\u552e\u7968\u673a\u914d\u7f6e"));
      this.pos = null;
      this.config = config;
      this.routes = List.of();
      this.returnTo = returnTo;
      this.virtualSave = save;
      this.kind = -1;
      this.configured = false;
   }

   protected void init() {
      boolean led = this.config.supports(4);
      boolean color = this.config.supports(2);
      boolean showMode = this.virtualSave == null;
      boolean compact = this.height < 312;
      int rowH = compact ? 16 : 20;
      int labH = compact ? 9 : 11;
      int gapAfterField = compact ? 2 : 6;
      int gapGroup = compact ? 4 : 10;
      int gapTight = compact ? 2 : 6;
      int gapCancel = compact ? 4 : 12;
      int padBottom = compact ? 6 : 10;
      this.btnH = rowH;
      int cursor = compact ? 20 : 26;
      int modeLabelRel = showMode ? cursor : -1;
      if (showMode) {
         cursor += labH;
      }

      int modeBtnRel = showMode ? cursor : -1;
      if (showMode) {
         cursor += rowH;
      }

      int textLabelRel = -1;
      int textFieldRel = -1;
      int textColorRel = -1;
      int layoutLabelRel = -1;
      int displayRel = -1;
      int alignRel = -1;
      int fitRel = -1;
      if (led) {
         cursor += showMode ? gapGroup : (compact ? 2 : 4);
         textLabelRel = cursor;
         cursor += labH;
         textFieldRel = cursor;
         cursor += rowH + gapAfterField;
         textColorRel = cursor;
         cursor += rowH + gapGroup;
         layoutLabelRel = cursor;
         cursor += labH;
         displayRel = cursor;
         cursor += rowH + gapTight;
         alignRel = cursor;
         cursor += rowH + gapTight;
         fitRel = cursor;
         cursor += rowH;
      }

      int appearanceLabelRel = -1;
      int appearanceRel = -1;
      if (color) {
         cursor += compact ? 4 : gapGroup;
         appearanceLabelRel = cursor;
         cursor += labH;
         appearanceRel = cursor;
         cursor += rowH;
      }

      cursor += gapCancel;
      int cancelRel = cursor;
      cursor += rowH;
      this.panelH = cursor + padBottom;
      this.panelX = this.width / 2 - 130;
      this.panelY = this.height / 2 - this.panelH / 2;
      this.contentX = this.width / 2 - 120;
      this.modeLabelY = showMode ? this.panelY + modeLabelRel : -1;
      this.textLabelY = this.panelY + textLabelRel;
      this.layoutLabelY = this.panelY + layoutLabelRel;
      this.appearanceLabelY = this.panelY + appearanceLabelRel;
      this.textColorRowY = this.panelY + textColorRel;
      this.appearanceRowY = this.panelY + appearanceRel;
      int left = this.contentX;
      this.modeButtons.clear();
      if (showMode) {
         String[] modeNames = new String[]{"\u65b9\u901f", "MTR \u539f\u7248", "\u5173\u673a"};

         for(int i = 0; i < 3; ++i) {
            int modeIndex = i;
            Button button = Button.builder(Component.literal(modeNames[i]), (b) -> {
               this.config = this.config.with(modeIndex, this.config.colorSource(), this.config.custom(), this.config.line(), this.config.text(), false);
               this.refresh();
            }).bounds(left + i * 82, this.panelY + modeBtnRel, 76, this.btnH).build();
            button.active = this.config.supports(1);
            this.modeButtons.add(button);
            this.addRenderableWidget(button);
         }
      }

      this.displayButtons.clear();
      this.fitButtons.clear();
      this.alignButtons.clear();
      if (led) {
         this.textField = new EditBox(this.font, left, this.panelY + textFieldRel, 240, this.btnH, Component.literal("\u5c4f\u5e55\u6587\u5b57"));
         this.textField.setMaxLength(256);
         this.textField.setValue(this.config.text());
         this.textField.setResponder((s) -> this.config = this.config.withText(s));
         this.addRenderableWidget(this.textField);
         this.textColorButton = Button.builder(Component.literal("\u9009\u62e9\u989c\u8272"), (b) -> this.minecraft.setScreen(new ColorPickerScreen(this, "\u6587\u5b57\u989c\u8272", this.config.textColor(), (rgb) -> {
               this.config = this.config.withTextColor(rgb);
               this.minecraft.setScreen(this);
            }))).bounds(left, this.panelY + textColorRel, 158, this.btnH).build();
         this.addRenderableWidget(this.textColorButton);
         String[] displayNames = new String[]{"\u56fa\u5b9a", "\u6eda\u52a8", "\u534e\u4e3d"};

         for(int i = 0; i < 3; ++i) {
            int displayIndex = i;
            Button button = Button.builder(Component.literal(displayNames[i]), (b) -> {
               this.config = this.config.withDisplayMode(displayIndex);
               this.refresh();
            }).bounds(left + i * 82, this.panelY + displayRel, 76, this.btnH).build();
            this.displayButtons.add(button);
            this.addRenderableWidget(button);
         }

         String[] fitNames = new String[]{"\u7f29\u653e", "\u622a\u65ad", "\u8de8\u533a"};
         int[] fitValues = new int[]{1, 0, 2};

         for(int i = 0; i < 3; ++i) {
            int value = fitValues[i];
            Button button = Button.builder(Component.literal(fitNames[i]), (b) -> {
               this.config = this.config.withFit(value);
               this.refresh();
            }).bounds(left + i * 82, this.panelY + fitRel, 76, this.btnH).build();
            this.fitButtons.add(button);
            this.addRenderableWidget(button);
         }

         String[] alignNames = new String[]{"\u9760\u5de6", "\u5c45\u4e2d", "\u9760\u53f3"};

         for(int i = 0; i < 3; ++i) {
            int value = i;
            Button button = Button.builder(Component.literal(alignNames[i]), (b) -> {
               this.config = this.config.withAlign(value);
               this.refresh();
            }).bounds(left + i * 82, this.panelY + alignRel, 76, this.btnH).build();
            this.alignButtons.add(button);
            this.addRenderableWidget(button);
         }
      }

      if (color) {
         this.appearanceButton = Button.builder(Component.literal("\u9009\u62e9\u989c\u8272"), (b) -> {
            int source = this.config.colorSource();
            int station = this.stationColorRgb();
            int line = this.lineColorRgb();
            this.minecraft.setScreen(new ColorPickerScreen(this, "\u5916\u89c2\u989c\u8272", this.config.custom() & 16777215, source, station, line, this.config.stationId(), this.config.lineId(), (newSource, rgb, stationId, stationColor, lineId, lineColor) -> {
               this.config = this.config.withAppearance(newSource, newSource == 2 ? rgb : this.config.custom(), newSource != 1 && lineId == 0L ? this.config.line() : lineColor, stationId, stationId != 0L ? stationColor : 0, lineId);
               this.minecraft.setScreen(this);
            }));
         }).bounds(left, this.panelY + appearanceRel, 158, this.btnH).build();
         this.addRenderableWidget(this.appearanceButton);
      }

      Button cancel = Button.builder(Component.literal("\u53d6\u6d88"), (b) -> this.cancelAndClose()).bounds(this.width / 2 - 58, this.panelY + cancelRel, 116, this.btnH).build();
      this.addRenderableWidget(cancel);
      this.refresh();
   }

   public void onClose() {
      MachineConfig finalConfig = this.config.normalized();
      if (this.virtualSave != null) {
         this.virtualSave.accept(finalConfig);
         if (this.minecraft != null) {
            this.minecraft.setScreen(this.returnTo);
         }

      } else {
         FriendlyByteBuf buf = Net.buf();
         buf.writeBlockPos(this.pos);
         buf.writeVarInt(finalConfig.mode());
         buf.writeVarInt(finalConfig.colorSource());
         buf.writeInt(finalConfig.custom());
         buf.writeInt(finalConfig.line());
         buf.writeInt(finalConfig.textColor());
         buf.writeUtf(finalConfig.text(), 256);
         buf.writeVarInt(finalConfig.displayMode());
         buf.writeVarInt(finalConfig.fitMode());
         buf.writeVarInt(finalConfig.align());
         buf.writeLong(finalConfig.stationId());
         buf.writeInt(finalConfig.stationColor());
         buf.writeLong(finalConfig.lineId());
         buf.writeBoolean(this.locked);
         Net.sendToServer(MachineConfigNet.CHANNEL_SAVE, buf);
         super.onClose();
      }
   }

   private void cancelAndClose() {
      if (this.virtualSave != null) {
         if (this.minecraft != null) {
            this.minecraft.setScreen(this.returnTo);
         }

      } else {
         super.onClose();
      }
   }

   private int appearanceRgb() {
      if (this.config.colorSource() == 2) {
         return this.config.custom() & 16777215;
      } else {
         return this.config.colorSource() == 1 ? this.lineColorRgb() : this.stationColorRgb();
      }
   }

   private int stationColorRgb() {
      int chosen = this.config.stationColor() & 16777215;
      if (chosen != 0) {
         return chosen;
      } else {
         try {
            if (this.pos != null && this.minecraft != null && this.minecraft.level != null) {
               int rgb = PoleColors.resolve(this.minecraft.level, this.pos) & 16777215;
               if (rgb != 0) {
                  return rgb;
               }
            }
         } catch (Throwable var3) {
         }

         return 16777215;
      }
   }

   private int lineColorRgb() {
      int chosen = this.config.line() & 16777215;
      if (chosen != 0) {
         return chosen;
      } else {
         try {
            if (this.pos != null && this.minecraft != null && this.minecraft.level != null) {
               int rgb = PoleColors.resolveLine(this.minecraft.level, this.pos) & 16777215;
               if (rgb != 0) {
                  return rgb;
               }
            }
         } catch (Throwable var3) {
         }

         return 16777215;
      }
   }

   private void refresh() {
      this.locked = this.virtualSave == null && this.kind >= 0 && DashboardCache.get().ticketOverridden(this.kind, this.configured);
      Component lockTip = Component.translatable("screen.mtrlte.locked.tooltip").withStyle(ChatFormatting.RED);
      String[] modeNames = new String[]{"\u65b9\u901f", "MTR \u539f\u7248", "\u5173\u673a"};

      for(int i = 0; i < this.modeButtons.size(); ++i) {
         ((Button)this.modeButtons.get(i)).setMessage(Component.literal((this.config.mode() == i ? "\u25b6 " : "") + modeNames[i]));
      }

      String[] displayNames = new String[]{"\u56fa\u5b9a", "\u6eda\u52a8", "\u534e\u4e3d"};

      for(int i = 0; i < this.displayButtons.size(); ++i) {
         Button button = (Button)this.displayButtons.get(i);
         button.active = !this.locked;
         button.setTooltip(this.locked ? Tooltip.create(lockTip) : null);
         button.setMessage(Component.literal((this.config.displayMode() == i ? "\u25b6 " : "") + displayNames[i]));
      }

      boolean notScroll = this.config.displayMode() != 1;
      String[] fitNames = new String[]{"\u7f29\u653e", "\u622a\u65ad", "\u8de8\u533a"};
      int[] fitValues = new int[]{1, 0, 2};

      for(int i = 0; i < this.fitButtons.size(); ++i) {
         Button button = (Button)this.fitButtons.get(i);
         button.active = notScroll && !this.locked;
         button.setTooltip(this.locked ? Tooltip.create(lockTip) : null);
         button.setMessage(Component.literal((this.config.fitMode() == fitValues[i] ? "\u25b6 " : "") + fitNames[i]));
      }

      String[] alignNames = new String[]{"\u9760\u5de6", "\u5c45\u4e2d", "\u9760\u53f3"};

      for(int i = 0; i < this.alignButtons.size(); ++i) {
         Button button = (Button)this.alignButtons.get(i);
         button.active = notScroll && !this.locked;
         button.setTooltip(this.locked ? Tooltip.create(lockTip) : null);
         button.setMessage(Component.literal((this.config.align() == i ? "\u25b6 " : "") + alignNames[i]));
      }

      if (this.textField != null) {
         this.textField.setEditable(!this.locked);
         this.textField.setTooltip(this.locked ? Tooltip.create(lockTip) : null);
      }

      if (this.textColorButton != null) {
         this.textColorButton.active = !this.locked;
         this.textColorButton.setTooltip(this.locked ? Tooltip.create(lockTip) : null);
      }

      if (this.appearanceButton != null) {
         this.appearanceButton.active = !this.locked;
         this.appearanceButton.setTooltip(this.locked ? Tooltip.create(lockTip) : null);
      }

   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      LtedUi.overlay(context, this.width, this.height);
      LtedUi.panel(context, this.panelX, this.panelY, 260, this.panelH);
      context.drawCenteredString(this.font, this.title, this.width / 2, this.panelY + 10, 16777215);
      if (this.modeLabelY >= 0) {
         context.drawString(this.font, Component.literal("\u6a21\u5f0f"), this.contentX, this.modeLabelY, 11184810);
      }

      if (this.config.supports(4)) {
         context.drawString(this.font, Component.literal("\u6587\u6848"), this.contentX, this.textLabelY, 11184810);
         context.drawString(this.font, Component.literal("\u6392\u7248"), this.contentX, this.layoutLabelY, 11184810);
         this.drawSwatch(context, this.contentX + 158 + 6, this.textColorRowY, this.config.textColor());
      }

      if (this.config.supports(2)) {
         context.drawString(this.font, Component.literal("\u5916\u89c2"), this.contentX, this.appearanceLabelY, 11184810);
         this.drawSwatch(context, this.contentX + 158 + 6, this.appearanceRowY, this.appearanceRgb());
      }

      super.render(context, mouseX, mouseY, delta);
   }

   private void drawSwatch(GuiGraphics context, int x, int y, int rgb) {
      context.fill(x, y, x + 76, y + this.btnH, -16777216 | rgb & 16777215);
      context.renderOutline(x, y, 76, this.btnH, -6645094);
   }

   public boolean isPauseScreen() {
      return false;
   }
}
