package dev.js.mtrheadlight.machine;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.compat.Buttons;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;

public final class MachineConfigScreen extends Screen {
   private static final int W = 240;
   private final BlockPos pos;
   private final List<RouteChoice> routes;
   private MachineConfig config;
   private final List<Button> modeButtons = new ArrayList();
   private final List<Button> sourceButtons = new ArrayList();
   private Button customButton;
   private Button routeButton;
   private Button scrollButton;

   public MachineConfigScreen(BlockPos pos, MachineConfig config, List<RouteChoice> routes) {
      super(new TextComponent("\u552e\u7968\u673a\u8bbe\u7f6e"));
      this.pos = pos;
      this.config = config;
      this.routes = routes;
   }

   protected void init() {
      int left = this.width / 2 - 120;
      int y = this.height / 2 - 84;
      String[] modeNames = new String[]{"\u65b9\u901f", "\u539f\u7248", "\u5173\u673a"};
      this.modeButtons.clear();

      for(int i = 0; i < 3; ++i) {
         Button button = Buttons.builder(new TextComponent(modeNames[i]), (b) -> {
            this.config = this.config.with(i, this.config.colorSource(), this.config.custom(), this.config.line(), this.config.text(), this.config.scroll());
            this.refresh();
         }).dimensions(left + i * 80, y, 76, 20).build();
         button.active = this.config.supports(1);
         this.modeButtons.add(button);
         this.addRenderableWidget(button);
      }

      y += 28;
      if (this.config.supports(2)) {
         String[] sourceNames = new String[]{"\u8f66\u7ad9\u8272", "\u7ebf\u8def\u8272", "\u81ea\u9009\u8272"};
         this.sourceButtons.clear();

         for(int i = 0; i < 3; ++i) {
            int value = i;
            Button button = Buttons.builder(new TextComponent(sourceNames[i]), (b) -> {
               this.config = this.config.with(this.config.mode(), value, this.config.custom(), this.config.line(), this.config.text(), this.config.scroll());
               this.refresh();
            }).dimensions(left + i * 80, y, 76, 20).build();
            this.sourceButtons.add(button);
            this.addRenderableWidget(button);
         }

         y += 28;
         this.customButton = Buttons.builder(new TextComponent("\u81ea\u9009\u989c\u8272\u2026"), (b) -> this.minecraft.setScreen(new ColorPickerScreen(this, "\u9762\u677f\u989c\u8272", this.config.custom(), (rgb) -> {
               this.config = this.config.with(this.config.mode(), this.config.colorSource(), rgb & 16777215, this.config.line(), this.config.text(), this.config.scroll());
               this.minecraft.setScreen(this);
            }))).dimensions(left, y, 116, 20).build();
         this.addRenderableWidget(this.customButton);
         this.routeButton = Buttons.builder(this.routeLabel(), (b) -> this.minecraft.setScreen(new RouteSelectScreen(this, this.routes, (color) -> {
               this.config = this.config.with(this.config.mode(), this.config.colorSource(), this.config.custom(), color, this.config.text(), this.config.scroll());
               this.minecraft.setScreen(this);
            }))).dimensions(left + 122, y, 118, 20).build();
         this.addRenderableWidget(this.routeButton);
         y += 28;
      }

      if (this.config.supports(4)) {
         EditBox field = new EditBox(this.font, left, y, 170, 20, new TextComponent("LED \u6587\u5b57"));
         field.setMaxLength(64);
         field.setValue(this.config.text());
         field.setResponder((s) -> this.config = this.config.with(this.config.mode(), this.config.colorSource(), this.config.custom(), this.config.line(), s, this.config.scroll()));
         this.addRenderableWidget(field);
         this.scrollButton = Buttons.builder(this.scrollLabel(), (b) -> {
            this.config = this.config.with(this.config.mode(), this.config.colorSource(), this.config.custom(), this.config.line(), this.config.text(), !this.config.scroll());
            b.setMessage(this.scrollLabel());
         }).dimensions(left + 178, y, 62, 20).build();
         this.addRenderableWidget(this.scrollButton);
         y += 32;
      }

      this.addRenderableWidget(Buttons.builder(new TextComponent("\u5b8c\u6210"), (b) -> {
         MachineConfig finalConfig = this.config.normalized();
         FriendlyByteBuf buf = PacketByteBufs.create();
         buf.writeBlockPos(this.pos);
         buf.writeVarInt(finalConfig.mode());
         buf.writeVarInt(finalConfig.colorSource());
         buf.writeInt(finalConfig.custom());
         buf.writeInt(finalConfig.line());
         buf.writeUtf(finalConfig.text(), 128);
         buf.writeBoolean(finalConfig.scroll());
         ClientPlayNetworking.send(MachineConfigNet.CHANNEL_SAVE, buf);
         this.onClose();
      }).dimensions(left, y, 116, 20).build());
      this.addRenderableWidget(Buttons.builder(new TextComponent("\u53d6\u6d88"), (b) -> this.onClose()).dimensions(left + 124, y, 116, 20).build());
      this.refresh();
   }

   private Component scrollLabel() {
      return new TextComponent(this.config.scroll() ? "\u6eda\u52a8" : "\u56fa\u5b9a");
   }

   private Component routeLabel() {
      for(RouteChoice route : this.routes) {
         if ((route.color() & 16777215) == (this.config.line() & 16777215)) {
            return new TextComponent("\u7ebf\u8def\uff1a" + route.name());
         }
      }

      return new TextComponent(String.format("\u7ebf\u8def\uff1a#%06X", this.config.line()));
   }

   private void refresh() {
      String[] modeNames = new String[]{"\u65b9\u901f", "\u539f\u7248", "\u5173\u673a"};

      for(int i = 0; i < this.modeButtons.size(); ++i) {
         ((Button)this.modeButtons.get(i)).setMessage(new TextComponent((this.config.mode() == i ? "\u25b6 " : "") + modeNames[i]));
      }

      String[] sourceNames = new String[]{"\u8f66\u7ad9\u8272", "\u7ebf\u8def\u8272", "\u81ea\u9009\u8272"};

      for(int i = 0; i < this.sourceButtons.size(); ++i) {
         ((Button)this.sourceButtons.get(i)).setMessage(new TextComponent((this.config.colorSource() == i ? "\u25b6 " : "") + sourceNames[i]));
      }

      if (this.customButton != null) {
         this.customButton.active = this.config.colorSource() == 2;
         this.customButton.setMessage(new TextComponent(String.format("\u81ea\u9009\u989c\u8272\uff1a#%06X", this.config.custom())));
      }

      if (this.routeButton != null) {
         this.routeButton.active = this.config.colorSource() == 1;
         this.routeButton.setMessage(this.routeLabel());
      }

      if (this.scrollButton != null) {
         this.scrollButton.setMessage(this.scrollLabel());
      }

   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      this.centeredShadow(matrices, this.title, this.width / 2, this.height / 2 - 104, 16777215);
      super.render(matrices, mouseX, mouseY, delta);
   }

   public boolean isPauseScreen() {
      return false;
   }

   private void centeredShadow(PoseStack matrices, Component text, int cx, int y, int color) {
      drawString(matrices, this.font, text, cx - this.font.width(text) / 2, y, color);
   }
}
