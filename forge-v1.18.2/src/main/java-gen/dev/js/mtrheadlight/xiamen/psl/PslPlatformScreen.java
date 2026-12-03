package dev.js.mtrheadlight.xiamen.psl;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.compat.Buttons;
import java.util.function.LongConsumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;

public final class PslPlatformScreen extends Screen {
   private static final int ROW = 20;
   private static final int VISIBLE = 10;
   private final Screen parent;
   private final long[] ids;
   private final String[] names;
   private final LongConsumer onPick;
   private int page;

   public PslPlatformScreen(Screen parent, long[] ids, String[] names, LongConsumer onPick) {
      super(new TextComponent("\u9009\u62e9\u7ad9\u53f0"));
      this.parent = parent;
      this.ids = ids;
      this.names = names;
      this.onPick = onPick;
   }

   private void rebuild() {
      this.clearWidgets();
      this.init();
   }

   protected void init() {
      int left = this.width / 2 - 120;
      int top = this.height / 2 - 100;
      int pages = Math.max(1, (this.ids.length + 10 - 1) / 10);
      this.page = Math.max(0, Math.min(this.page, pages - 1));
      int from = this.page * 10;
      int to = Math.min(this.ids.length, from + 10);

      for(int i = from; i < to; ++i) {
         int index = i;
         String label = this.names[i] != null && !this.names[i].isEmpty() ? this.names[i] : "\u7ad9\u53f0 #" + this.ids[i];
         this.addRenderableWidget(Buttons.builder(new TextComponent(label), (b) -> {
            this.onPick.accept(this.ids[index]);
            this.onClose();
         }).dimensions(left, top + (i - from) * 20, 240, 18).build());
      }

      if (pages > 1) {
         this.addRenderableWidget(Buttons.builder(new TextComponent("\u25c0"), (b) -> {
            this.page = (this.page + pages - 1) % pages;
            this.rebuild();
         }).dimensions(left, top + 200 + 6, 40, 20).build());
         this.addRenderableWidget(Buttons.builder(new TextComponent(this.page + 1 + "/" + pages), (b) -> {
         }).dimensions(left + 44, top + 200 + 6, 152, 20).build());
         this.addRenderableWidget(Buttons.builder(new TextComponent("\u25b6"), (b) -> {
            this.page = (this.page + 1) % pages;
            this.rebuild();
         }).dimensions(left + 200, top + 200 + 6, 40, 20).build());
      }

      this.addRenderableWidget(Buttons.builder(new TextComponent("\u53d6\u6d88"), (b) -> this.onClose()).dimensions(left + 70, top + 200 + 34, 100, 20).build());
   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      this.centered(matrices, this.title, this.height / 2 - 120, 16777215);
      if (this.ids.length == 0) {
         this.centered(matrices, new TextComponent("\u8fd9\u4e2a\u4e16\u754c\u6ca1\u6709\u7ad9\u53f0\u6570\u636e"), this.height / 2 - 60, 11184810);
      }

      super.render(matrices, mouseX, mouseY, delta);
   }

   private void centered(PoseStack matrices, Component text, int y, int color) {
      this.font.drawShadow(matrices, text, (float)(this.width - this.font.width(text)) / 2.0F, (float)y, color);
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
