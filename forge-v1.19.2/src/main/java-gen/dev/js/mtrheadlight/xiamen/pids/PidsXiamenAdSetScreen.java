package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ButtonWidgetBuilder;
import dev.js.mtrheadlight.compat.GuiText;
import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

public final class PidsXiamenAdSetScreen extends Screen {
   private static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
   private static final int SIDE = 20;
   private static final int ROW_H = 20;
   private static final int PITCH = 24;
   private static final int LIST_TOP = 92;
   private static final int REMOVE_W = 24;
   private static final int PAGER_W = 56;
   private final Screen parent;
   private int page;
   private int rowsPerPage = 1;
   private int listW;

   public PidsXiamenAdSetScreen(Screen parent) {
      super(tr("screen.mtrlte.pids_ad_set"));
      this.parent = parent;
   }

   private static MutableComponent tr(String key, Object... args) {
      return Component.translatable(key, args);
   }

   protected void init() {
      this.listW = Math.max(120, this.width - 40);
      int footerY = this.height - 34;
      int pagerY = footerY - 28;
      int listBottom = pagerY - 8;
      this.rowsPerPage = Math.max(1, (listBottom - 116) / 24);
      PidsAdSet set = PidsAdSetCache.get();
      List<String> images = set.images();
      int pages = Math.max(1, (images.size() + this.rowsPerPage - 1) / this.rowsPerPage);
      this.page = Math.max(0, Math.min(this.page, pages - 1));
      this.addRenderableWidget(ButtonWidgetBuilder.create(toggleLabel(set), (b) -> {
         PidsAdSet next = PidsAdSetCache.get();
         next.setEnabled(!next.enabled());
         PidsAdSetCache.save(next);
         this.reinit();
      }).dimensions(20, 34, this.listW, 20).build());
      this.addRenderableWidget(ButtonWidgetBuilder.create(tr("btn.pids_ad_set.add"), (b) -> this.openPicker()).dimensions(20, 58, this.listW, 20).build());
      // 强制覆盖：开了才无视「每块屏自己勾的分类」
      this.addRenderableWidget(ButtonWidgetBuilder.create(PidsXiamenSettings.forceAdSet() ? tr("opt.pids_ad_set.force_on") : tr("opt.pids_ad_set.force_off"), (b) -> {
         PidsXiamenSettings.setForceAdSet(!PidsXiamenSettings.forceAdSet());
         this.reinit();
      }).dimensions(20, 82, this.listW, 20).build());
      int from = this.page * this.rowsPerPage;
      int to = Math.min(images.size(), from + this.rowsPerPage);
      int y = 116;

      for(int i = from; i < to; ++i) {
         String image = (String)images.get(i);
         this.addRenderableWidget(ButtonWidgetBuilder.create(tr("btn.pids_ad_set.remove"), (b) -> {
            PidsAdSet next = PidsAdSetCache.get();
            next.remove(image);
            PidsAdSetCache.save(next);
            this.reinit();
         }).dimensions(this.width - 20 - 24, y, 24, 20).build());
         y += 24;
      }

      if (pages > 1) {
         Button prev = ButtonWidgetBuilder.create(tr("gui.mtrlte.pids_xiamen.page_prev"), (b) -> this.turnPage(-1)).dimensions(20, pagerY, 56, 20).build();
         prev.active = this.page > 0;
         this.addRenderableWidget(prev);
         Button next = ButtonWidgetBuilder.create(tr("gui.mtrlte.pids_xiamen.page_next"), (b) -> this.turnPage(1)).dimensions(this.width - 20 - 56, pagerY, 56, 20).build();
         next.active = this.page < pages - 1;
         this.addRenderableWidget(next);
      }

      int half = (this.listW - 8) / 2;
      Button clear = ButtonWidgetBuilder.create(tr("btn.pids_ad_set.clear"), (b) -> {
         PidsAdSet next = PidsAdSetCache.get();
         next.clear();
         PidsAdSetCache.save(next);
         this.reinit();
      }).dimensions(20, footerY, half, 20).build();
      clear.active = !images.isEmpty();
      this.addRenderableWidget(clear);
      this.addRenderableWidget(ButtonWidgetBuilder.create(tr("btn.back"), (b) -> this.back()).dimensions(20 + half + 8, footerY, half, 20).build());
   }

   private static Component toggleLabel(PidsAdSet set) {
      if (!set.enabled()) {
         return tr("opt.pids_ad_set.off");
      } else {
         return set.size() == 0 ? tr("opt.pids_ad_set.empty") : tr("opt.pids_ad_set.on", set.size());
      }
   }

   private static Component rowLabel(int index, String image) {
      PidsXiamenAds.Ad ad = PidsXiamenAds.adWithImage(image);
      Component caption;
      if (ad == null) {
         caption = tr("gui.mtrlte.pids_ad_set.missing", image);
      } else if (ad.text() != null && !ad.text().getString().isBlank()) {
         caption = ad.text();
      } else {
         caption = Component.literal(image);
      }

      return tr("gui.mtrlte.pids_ad_set.row", index + 1, caption);
   }

   private void turnPage(int delta) {
      this.page = Math.max(0, this.page + delta);
      this.rebuildWidgets();
   }

   private void openPicker() {
      if (this.minecraft != null) {
         try {
            this.minecraft.setScreen(new PidsXiamenAdSetPickScreen(this));
         } catch (Throwable var2) {
            LteLog.LOGGER.warn("[lte] xiamen pids ad set: could not open the picker", var2);
         }
      }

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
      PidsAdSet set = PidsAdSetCache.get();
      String count = tr("gui.mtrlte.pids_ad_set.count", set.size()).getString();
      GuiText.drawCenteredWithShadow(matrices, this.font, this.title, this.width / 2, 10, 16777215);
      GuiText.drawCenteredWithShadow(matrices, this.font, tr("gui.mtrlte.pids_ad_set.hint"), this.width / 2, 22, 11579568);
      if (set.size() == 0) {
         GuiText.drawCenteredWithShadow(matrices, this.font, tr("gui.mtrlte.pids_ad_set.empty"), this.width / 2, 122, 9474192);
      } else {
         drawString(matrices, this.font, Component.literal(count), 20, 104, 10526880);
         int from = this.page * this.rowsPerPage;
         int to = Math.min(set.size(), from + this.rowsPerPage);
         int maxW = this.listW - 24 - 12;

         for(int i = from; i < to; ++i) {
            String text = this.font.plainSubstrByWidth(rowLabel(i, (String)set.images().get(i)).getString(), maxW);
            drawString(matrices, this.font, Component.literal(text), 24, 116 + (i - from) * 24 + 6, 16777215);
         }
      }

      GuiText.drawCenteredWithShadow(matrices, this.font, tr("hint.author"), this.width / 2, this.height - 14, 11579568);
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      this.back();
   }
}
