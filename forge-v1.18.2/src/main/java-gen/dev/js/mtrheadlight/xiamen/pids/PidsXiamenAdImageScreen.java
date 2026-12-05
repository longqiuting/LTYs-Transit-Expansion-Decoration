package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.Buttons;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PidsXiamenAdImageScreen extends Screen {
   private static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
   private static final int LIST_TOP = 40;
   private static final int ROW_H = 20;
   private static final int PITCH = 24;
   private static final int SIDE = 20;
   private static final int PAGER_W = 56;
   private static final int DONE_W = 144;
   private final Screen parent;
   private final BlockPos dataPos;
   private final List<PidsXiamenAdImageScreen.Row> rows = new ArrayList();
   private String current = "";
   private int page;
   private int rowsPerPage = 1;
   private int listW;

   public PidsXiamenAdImageScreen(Screen parent, BlockPos dataPos) {
      super(tr("screen.mtrlte.pids_ad_image"));
      this.parent = parent;
      this.dataPos = dataPos;
      this.readCurrent();
      this.buildRows();
   }

   private static MutableComponent tr(String key, Object... args) {
      return new TranslatableComponent(key, args);
   }

   private void readCurrent() {
      try {
         Minecraft client = Minecraft.getInstance();
         if (client == null || client.level == null) {
            return;
         }

         BlockEntity var3 = client.level.getBlockEntity(this.dataPos);
         if (var3 instanceof PidsXiamenBlockEntity) {
            PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)var3;
            this.current = pids.getAdImage();
         }
      } catch (Throwable var4) {
         LteLog.LOGGER.debug("[lte] xiamen pids: could not read the advertisement image", var4);
      }

   }

   private void buildRows() {
      this.rows.clear();
      this.rows.add(new PidsXiamenAdImageScreen.Row("", tr("btn.pids_ad_image.clear")));

      try {
         for(PidsXiamenAds.Ad ad : PidsXiamenAds.allAds()) {
            if (ad != null && ad.image() != null) {
               String image = ad.image().toString();
               Component label = (Component)(ad.text() != null && !ad.text().getString().isBlank() ? ad.text() : new TextComponent(image));
               this.rows.add(new PidsXiamenAdImageScreen.Row(image, label));
            }
         }
      } catch (Throwable var5) {
         LteLog.LOGGER.warn("[lte] xiamen pids: could not list the advertisements", var5);
      }

   }

   protected void init() {
      this.listW = Math.max(80, this.width - 40);
      int doneY = this.height - 40;
      int pagerY = doneY - 28;
      int listBottom = pagerY - 12;
      this.rowsPerPage = Math.max(1, (listBottom - 40) / 24);
      int pages = Math.max(1, (this.rows.size() + this.rowsPerPage - 1) / this.rowsPerPage);
      this.page = Math.max(0, Math.min(this.page, pages - 1));
      int from = this.page * this.rowsPerPage;
      int to = Math.min(this.rows.size(), from + this.rowsPerPage);
      int y = 40;

      for(int i = from; i < to; ++i) {
         PidsXiamenAdImageScreen.Row row = (PidsXiamenAdImageScreen.Row)this.rows.get(i);
         Component label = (Component)(row.image().equals(this.current) ? tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", row.label()) : row.label());
         this.addRenderableWidget(Buttons.builder(label, (b) -> this.pick(row.image())).dimensions(20, y, this.listW, 20).build());
         y += 24;
      }

      this.addRenderableWidget(Buttons.builder(tr("gui.done"), (b) -> this.back()).dimensions(this.width / 2 - 72, doneY, 144, 20).build());
      if (pages > 1) {
         Button prev = Buttons.builder(tr("gui.mtrlte.pids_xiamen.page_prev"), (b) -> this.turnPage(-1)).dimensions(20, pagerY, 56, 20).build();
         prev.active = this.page > 0;
         this.addRenderableWidget(prev);
         Button next = Buttons.builder(tr("gui.mtrlte.pids_xiamen.page_next"), (b) -> this.turnPage(1)).dimensions(this.width - 20 - 56, pagerY, 56, 20).build();
         next.active = this.page < pages - 1;
         this.addRenderableWidget(next);
      }

   }

   private void turnPage(int delta) {
      this.page = Math.max(0, this.page + delta);
      this.init(this.minecraft, this.width, this.height);
   }

   private void pick(String image) {
      this.current = image == null ? "" : image;

      try {
         Minecraft client = Minecraft.getInstance();
         if (client != null && client.level != null) {
            BlockEntity var4 = client.level.getBlockEntity(this.dataPos);
            if (var4 instanceof PidsXiamenBlockEntity) {
               PidsXiamenBlockEntity pids = (PidsXiamenBlockEntity)var4;
               pids.setAdImage(this.current);
            }
         }
      } catch (Throwable var5) {
         LteLog.LOGGER.debug("[lte] xiamen pids: could not apply the advertisement image locally", var5);
      }

      PidsXiamenNet.sendAdImage(this.dataPos, this.current);
      this.back();
   }

   private void back() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }

   }

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      super.render(matrices, mouseX, mouseY, delta);
      this.centeredShadow(matrices, this.title, this.width / 2, 10, 16777215);
      Component now = (Component)(this.current.isEmpty() ? tr("btn.pids_ad_image.clear") : this.labelOf(this.current));
      this.centeredShadow(matrices, tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", now), this.width / 2, 24, this.current.isEmpty() ? 9474192 : 11579568);
   }

   private void centeredShadow(PoseStack matrices, Component text, int cx, int y, int color) {
      drawString(matrices, this.font, text, cx - this.font.width(text) / 2, y, color);
   }

   private Component labelOf(String image) {
      for(PidsXiamenAdImageScreen.Row row : this.rows) {
         if (row.image().equals(image)) {
            return row.label();
         }
      }

      return new TextComponent(image);
   }

   public boolean isPauseScreen() {
      return false;
   }

   public void onClose() {
      this.back();
   }

   private static record Row(String image, Component label) {
   }
}
