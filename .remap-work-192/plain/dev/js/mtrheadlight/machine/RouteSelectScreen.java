package dev.js.mtrheadlight.machine;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.compat.ButtonWidgetBuilder;
import dev.js.mtrheadlight.compat.GuiText;
import java.util.List;
import java.util.function.IntConsumer;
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
         this.addRenderableWidget(ButtonWidgetBuilder.create(Component.literal(label), (b) -> {
            this.onPick.accept(choice.color());
            this.onClose();
         }).dimensions(left, top + (i - from) * 22, 220, 20).build());
      }

      if (pages > 1) {
         this.addRenderableWidget(ButtonWidgetBuilder.create(Component.literal("\u25c0"), (b) -> {
            this.page = (this.page + pages - 1) % pages;
            this.rebuildWidgets();
         }).dimensions(left, top + 198 + 6, 40, 20).build());
         this.addRenderableWidget(ButtonWidgetBuilder.create(Component.literal(this.page + 1 + "/" + pages), (b) -> {
         }).dimensions(left + 44, top + 198 + 6, 132, 20).build());
         this.addRenderableWidget(ButtonWidgetBuilder.create(Component.literal("\u25b6"), (b) -> {
            this.page = (this.page + 1) % pages;
            this.rebuildWidgets();
         }).dimensions(left + 180, top + 198 + 6, 40, 20).build());
      }

      this.addRenderableWidget(ButtonWidgetBuilder.create(Component.literal("\u53d6\u6d88"), (b) -> this.onClose()).dimensions(left + 60, top + 198 + 34, 100, 20).build());
   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      GuiText.drawCenteredWithShadow(matrices, this.font, this.title, this.width / 2, this.height / 2 - 120, 16777215);
      if (this.choices.isEmpty()) {
         GuiText.drawCenteredWithShadow(matrices, this.font, Component.literal("\u8fd9\u4e2a\u8f66\u7ad9\u6ca1\u6709\u7ebf\u8def\u6570\u636e"), this.width / 2, this.height / 2 - 60, 11184810);
      }

      super.render(matrices, mouseX, mouseY, delta);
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
