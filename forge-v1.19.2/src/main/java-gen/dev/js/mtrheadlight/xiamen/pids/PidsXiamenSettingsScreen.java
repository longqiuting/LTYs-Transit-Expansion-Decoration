package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.compat.ButtonWidgetBuilder;
import dev.js.mtrheadlight.compat.GuiText;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.Button.OnPress;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/**
 * LTE 仪表板 →「厦门 PIDS」：三个全局开关（本地时间 / 即将进站 / 广告）。
 *
 * <p>全局广告集的「强制覆盖」不在这里，在仪表板 → 全局广告集那一页（{@link PidsXiamenAdSetScreen}）。
 */
public final class PidsXiamenSettingsScreen extends Screen {
   private static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
   private static final int ROW_H = 20;
   private static final int PITCH = 25;
   private static final int GAP = 8;
   private static final int MAX_COLUMN = 320;
   /** 三行开关（本地时间 / 即将进站 / 广告）。 */
   private static final int ROWS = 4;
   private final Screen parent;
   private int colX;
   private int colW;
   private int listTop;

   public PidsXiamenSettingsScreen(Screen parent) {
      super(tr("screen.mtrlte.pids_xiamen"));
      this.parent = parent;
   }

   private static MutableComponent tr(String key, Object... args) {
      return Component.translatable(key, args);
   }

   protected void init() {
      this.colW = Math.min(320, this.width - 48);
      this.colX = this.width / 2 - this.colW / 2;
      // 三行开关 + 一行说明：按行数整体垂直居中，且不越过底部「返回」。
      int block = ROWS * 25 - 5;
      int centered = (this.height - block) / 2 - 10;
      int maxTop = this.height - 34 - 8 - block;
      this.listTop = Math.max(58, Math.min(centered, maxTop));
      int y = this.listTop;
      this.addButton(y, () -> tr(PidsXiamenSettings.localTime() ? "opt.xpids.localTime.on" : "opt.xpids.localTime.off"), (b) -> {
         PidsXiamenSettings.setLocalTime(!PidsXiamenSettings.localTime());
         this.reinit();
      });
      y += 25;
      this.addButton(y, () -> tr(PidsXiamenSettings.arriving() ? "opt.xpids.arriving.on" : "opt.xpids.arriving.off"), (b) -> {
         PidsXiamenSettings.setArriving(!PidsXiamenSettings.arriving());
         this.reinit();
      });
      y += 25;
      this.addButton(y, () -> tr(PidsXiamenSettings.advertisements() ? "opt.xpids.ads.on" : "opt.xpids.ads.off"), (b) -> {
         PidsXiamenSettings.setAdvertisements(!PidsXiamenSettings.advertisements());
         this.reinit();
      });
      y += 25;
      // 标签写的是「现在是什么」：开关开（true）= 隐藏「站」，所以跟别的行反过来取键。
      this.addButton(y, () -> tr(PidsXiamenSettings.hideStationSuffix() ? "opt.xpids.stationSuffix.off" : "opt.xpids.stationSuffix.on"), (b) -> {
         PidsXiamenSettings.setHideStationSuffix(!PidsXiamenSettings.hideStationSuffix());
         this.reinit();
      });
      int fy = this.height - 34;
      this.addRenderableWidget(ButtonWidgetBuilder.create(tr("btn.back"), (b) -> this.back()).dimensions(this.colX, fy, this.colW, 20).build());
   }

   private void addButton(int y, Supplier<Component> label, OnPress action) {
      this.addRenderableWidget(ButtonWidgetBuilder.create((Component)label.get(), action).dimensions(this.colX, y, this.colW, 20).build());
   }

   private void reinit() {
      this.rebuildWidgets();
   }

   private void back() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }

   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      super.render(matrices, mouseX, mouseY, delta);
      GuiText.drawCenteredWithShadow(matrices, this.font, this.title, this.width / 2, 22, 16777215);
      GuiText.drawCenteredWithShadow(matrices, this.font, tr("gui.mtrlte.pids_xiamen.global_hint"), this.width / 2, 38, 11579568);
      GuiText.drawCenteredWithShadow(matrices, this.font, tr("hint.author"), this.width / 2, this.height - 14, 11579568);
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      this.back();
   }
}
