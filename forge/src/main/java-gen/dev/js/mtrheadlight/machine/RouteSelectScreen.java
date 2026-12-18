package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.ui.LtedUi;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class RouteSelectScreen extends Screen {
   private static final int ROW = 22;
   private static final int VISIBLE = 9;
   private final Screen parent;
   private final List<RouteChoice> choices;
   private final IntConsumer onPick;
   private int page;

   public RouteSelectScreen(Screen parent, List<RouteChoice> choices, IntConsumer onPick) {
      super(Component.literal("\u9009\u62e9\u7ebf\u8def"));
      this.parent = parent;
      this.choices = choices;
      this.onPick = onPick;
   }

   protected void init() {
      int left = this.width / 2 - 110;
      int top = this.height / 2 - 100;
      int pages = Math.max(1, (this.choices.size() + 9 - 1) / 9);
      this.page = Math.max(0, Math.min(this.page, pages - 1));
      int from = this.page * 9;
      int to = Math.min(this.choices.size(), from + 9);

      for(int i = from; i < to; ++i) {
         RouteChoice choice = (RouteChoice)this.choices.get(i);
         String label = "\u25a0 " + choice.name();
         this.addRenderableWidget(Button.builder(Component.literal(label), (b) -> {
            this.onPick.accept(choice.color());
            this.onClose();
         }).bounds(left, top + (i - from) * 22, 220, 20).build());
      }

      if (pages > 1) {
         this.addRenderableWidget(Button.builder(Component.literal("\u25c0"), (b) -> {
            this.page = (this.page + pages - 1) % pages;
            this.rebuildWidgets();
         }).bounds(left, top + 198 + 6, 40, 20).build());
         this.addRenderableWidget(Button.builder(Component.literal(this.page + 1 + "/" + pages), (b) -> {
         }).bounds(left + 44, top + 198 + 6, 132, 20).build());
         this.addRenderableWidget(Button.builder(Component.literal("\u25b6"), (b) -> {
            this.page = (this.page + 1) % pages;
            this.rebuildWidgets();
         }).bounds(left + 180, top + 198 + 6, 40, 20).build());
      }

      this.addRenderableWidget(Button.builder(Component.literal("\u53d6\u6d88"), (b) -> this.onClose()).bounds(left + 75, top + 198 + 34, 100, 20).build());
   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      LtedUi.overlay(context, this.width, this.height);
      LtedUi.panel(context, this.width / 2 - 125, this.height / 2 - 115, 250, 230);
      context.drawCenteredString(this.font, this.title, this.width / 2, this.height / 2 - 120, 16777215);
      if (this.choices.isEmpty()) {
         context.drawCenteredString(this.font, Component.literal("\u6682\u65e0\u8f66\u7ad9\u7ebf\u8def\u6570\u636e"), this.width / 2, this.height / 2 - 60, -5592406);
      }

      super.render(context, mouseX, mouseY, delta);
   }

   public void onClose() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }

   }

   public boolean isPauseScreen() {
      return false;
   }
}
