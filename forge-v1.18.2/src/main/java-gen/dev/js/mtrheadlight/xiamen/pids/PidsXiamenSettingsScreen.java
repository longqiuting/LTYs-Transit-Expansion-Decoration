package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.compat.Buttons;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.Button.OnPress;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;

public final class PidsXiamenSettingsScreen extends Screen {
   private static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
   private static final int ROW_H = 20;
   private static final int PITCH = 25;
   private static final int GAP = 8;
   private static final int MAX_COLUMN = 320;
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
      return new TranslatableComponent(key, args);
   }

   protected void init() {
      this.colW = Math.min(320, this.width - 48);
      this.colX = this.width / 2 - this.colW / 2;
      int block = 95;
      int centered = (this.height - 95) / 2 - 10;
      int maxTop = this.height - 34 - 8 - 95;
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
      this.addButton(y, PidsXiamenSettingsScreen::adOverrideLabel, (b) -> this.openAdPicker());
      int fy = this.height - 34;
      this.addRenderableWidget(Buttons.builder(tr("btn.back"), (b) -> this.back()).dimensions(this.colX, fy, this.colW, 20).build());
   }

   private static Component adOverrideLabel() {
      String image = PidsXiamenSettings.adOverrideImage();
      if (image == null) {
         return tr("opt.xpids.adOverride.none");
      } else {
         PidsXiamenAds.Ad ad = PidsXiamenSettings.adOverride();
         if (ad == null) {
            return tr("opt.xpids.adOverride.missing", image);
         } else {
            Component caption = (Component)(ad.text() != null && !ad.text().getString().isBlank() ? ad.text() : new TextComponent(image));
            return tr("opt.xpids.adOverride.on", caption);
         }
      }
   }

   private void openAdPicker() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(new PidsXiamenAdPickScreen(this));
      }

   }

   private void addButton(int y, Supplier<Component> label, OnPress action) {
      this.addRenderableWidget(Buttons.builder((Component)label.get(), action).dimensions(this.colX, y, this.colW, 20).build());
   }

   private void reinit() {
      this.init(this.minecraft, this.width, this.height);
   }

   private void back() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }

   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      super.render(matrices, mouseX, mouseY, delta);
      this.centeredShadow(matrices, this.title, this.width / 2, 22, 16777215);
      this.centeredShadow(matrices, tr("gui.mtrlte.pids_xiamen.global_hint"), this.width / 2, 38, 11579568);
      this.centeredShadow(matrices, tr("hint.author"), this.width / 2, this.height - 14, 11579568);
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      this.back();
   }

   private void centeredShadow(PoseStack matrices, Component text, int cx, int y, int color) {
      drawString(matrices, this.font, text, cx - this.font.width(text) / 2, y, color);
   }
}
