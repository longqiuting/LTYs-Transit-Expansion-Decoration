package dev.js.mtrheadlight.xiamen.pids;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class PidsXiamenAdImageScreen extends Screen {
   private static final ResourceLocation OPTIONS_BACKGROUND = new ResourceLocation("textures/gui/options_background.png");
   private static final int SIDE = 20;
   private static final int LIST_TOP = 44;
   private static final int ROW_H = 20;
   private static final int PITCH = 22;
   private static final int LIST_MAX_H = 114;
   private static final int LIST_PAD = 2;
   private static final int DONE_W = 144;
   private final Screen parent;
   private final BlockPos dataPos;
   private final List<PidsXiamenAdImageScreen.Row> rows = new ArrayList();
   private String current = "";
   private int winX;
   private int winY;
   private int winW;
   private int winH = 114;
   private int maxScroll;
   private int scroll;
   private boolean draggingScroll;
   private int scrollGrab = -1;

   public PidsXiamenAdImageScreen(Screen parent, BlockPos dataPos) {
      super(tr("screen.mtrlte.pids_ad_image"));
      this.parent = parent;
      this.dataPos = dataPos;
      this.readCurrent();
      this.buildRows();
   }

   private static MutableComponent tr(String key, Object... args) {
      return Component.translatable(key, args);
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
               Component label = (Component)(ad.text() != null && !ad.text().getString().isBlank() ? ad.text() : Component.literal(image));
               this.rows.add(new PidsXiamenAdImageScreen.Row(image, label));
            }
         }
      } catch (Throwable var5) {
         LteLog.LOGGER.warn("[lte] xiamen pids: could not list the advertisements", var5);
      }

   }

   protected void init() {
      this.winW = Math.max(120, this.width - 40);
      this.winX = (this.width - this.winW) / 2;
      this.winY = 44;
      this.winH = Math.max(60, this.height - this.winY - 48);
      int contentH = 4 + Math.max(1, this.rows.size()) * 22;
      this.maxScroll = Math.max(0, contentH - this.winH);
      this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));
      int doneY = this.height - 40;
      this.addRenderableWidget(Button.builder(tr("btn.cancel"), (b) -> this.back()).bounds(this.width / 2 - 72, doneY, 144, 20).build());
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

   private boolean scrollable() {
      return this.maxScroll > 0;
   }

   private int thumbH() {
      int view = Math.max(1, this.winH - 4);
      return Math.max(12, view * view / Math.max(1, 4 + Math.max(1, this.rows.size()) * 22));
   }

   private void applyScrollFromMouse(double my, int grab) {
      int innerH = Math.max(1, this.winH - 4);
      int thumb = this.thumbH();
      int track = Math.max(1, innerH - thumb);
      double py = grab < 0 ? my - (double)(this.winY + 2) - (double)thumb / 2.0D : my - (double)grab - (double)(this.winY + 2);
      int v = (int)Math.round(Math.max(0.0D, Math.min((double)track, py)) * (double)this.maxScroll / (double)track);
      this.scroll = Math.max(0, Math.min(this.maxScroll, v));
   }

   private boolean hitScrollbar(double mx, double my) {
      if (!this.scrollable()) {
         return false;
      } else {
         int trackX = this.winX + this.winW - 7;
         return mx >= (double)(trackX - 2) && mx <= (double)(trackX + 9) && my >= (double)this.winY && my < (double)(this.winY + this.winH);
      }
   }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0 && this.hitScrollbar(mouseX, mouseY)) {
         int innerH = this.winH - 4;
         int thumb = this.thumbH();
         int thumbY = this.winY + 2 + (innerH - thumb) * this.scroll / Math.max(1, this.maxScroll);
         this.scrollGrab = mouseY >= (double)thumbY && mouseY < (double)(thumbY + thumb) ? (int)(mouseY - (double)thumbY) : -1;
         this.draggingScroll = true;
         this.applyScrollFromMouse(mouseY, this.scrollGrab);
         return true;
      } else {
         if (button == 0 && mouseX >= (double)this.winX && mouseX < (double)(this.winX + this.winW) && mouseY >= (double)(this.winY + 2) && mouseY < (double)(this.winY + this.winH - 2)) {
            int rel = (int)(mouseY - (double)(this.winY + 2) + (double)this.scroll);
            if (rel >= 0) {
               int idx = rel / 22;
               int rowTop = this.winY + 2 + idx * 22 - this.scroll;
               if (idx < this.rows.size() && mouseY >= (double)rowTop && mouseY < (double)(rowTop + 20)) {
                  this.pick(((PidsXiamenAdImageScreen.Row)this.rows.get(idx)).image());
                  return true;
               }
            }
         }

         return super.mouseClicked(mouseX, mouseY, button);
      }
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
      if (this.draggingScroll) {
         this.applyScrollFromMouse(mouseY, this.scrollGrab);
         return true;
      } else {
         return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
      }
   }

   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (this.draggingScroll) {
         this.draggingScroll = false;
         this.scrollGrab = -1;
         return true;
      } else {
         return super.mouseReleased(mouseX, mouseY, button);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
      if (this.scrollable() && mouseX >= (double)this.winX && mouseX < (double)(this.winX + this.winW) && mouseY >= (double)this.winY && mouseY < (double)(this.winY + this.winH)) {
         this.scroll = Math.max(0, Math.min(this.maxScroll, this.scroll - (int)Math.signum(amount) * 22));
         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, amount);
      }
   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      context.fillGradient(0, 0, this.width, this.height, -1072689136, -1072689136);
      super.render(context, mouseX, mouseY, delta);
      context.drawCenteredString(this.font, this.title, this.width / 2, 10, 16777215);
      Component now = (Component)(this.current.isEmpty() ? tr("btn.pids_ad_image.clear") : this.labelOf(this.current));
      context.drawCenteredString(this.font, tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", now), this.width / 2, 24, -5592406);
      int x = this.winX;
      int y = this.winY;
      int w = this.winW;
      int h = this.winH;
      int bottom = y + h;
      int innerTop = y + 2;
      int innerBottom = bottom - 2;
      context.fill(x, y, x + w, bottom, -15461356);
      context.renderOutline(x, y, w, h, -11184811);
      if (innerTop < innerBottom) {
         context.enableScissor(x + 1, innerTop, x + w - 1, innerBottom);
         int textMax = w - (this.scrollable() ? 44 : 34);
         boolean inWindow = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < bottom;

         for(int i = 0; i < this.rows.size(); ++i) {
            int rowTop = innerTop + i * 22 - this.scroll;
            if (rowTop + 20 > innerTop && rowTop < innerBottom) {
               PidsXiamenAdImageScreen.Row row = (PidsXiamenAdImageScreen.Row)this.rows.get(i);
               boolean checked = row.image().equals(this.current);
               boolean hovered = inWindow && mouseY >= Math.max(rowTop, innerTop) && mouseY < Math.min(rowTop + 20, innerBottom);
               if (hovered) {
                  context.fill(x + 1, rowTop, x + w - (this.scrollable() ? 7 : 1), rowTop + 20, 587202559);
               }

               String label = this.font.plainSubstrByWidth(row.label().getString(), textMax);
               context.drawString(this.font, Component.literal(label), x + 4, rowTop + 6, checked ? -1 : -5592406);
               int bx = x + w - (this.scrollable() ? 20 : 16);
               int by = rowTop + 5;
               context.fill(bx, by, bx + 10, by + 10, -15066598);
               context.renderOutline(bx, by, 10, 10, -6645094);
               if (checked) {
                  context.fill(bx + 2, by + 2, bx + 8, by + 8, -13057458);
                  context.renderOutline(bx + 2, by + 2, 6, 6, -2555939);
               }
            }
         }

         context.disableScissor();
      }

      if (this.scrollable()) {
         int trackX = x + w - 7;
         int trackH = Math.max(1, innerBottom - innerTop);
         context.fill(trackX, innerTop, trackX + 6, innerTop + trackH, 1090519039);
         int th = this.thumbH();
         int ty = innerTop + (trackH - th) * this.scroll / Math.max(1, this.maxScroll);
         context.fill(trackX, ty, trackX + 6, ty + th, -4210753);
      }

   }

   private Component labelOf(String image) {
      for(PidsXiamenAdImageScreen.Row row : this.rows) {
         if (row.image().equals(image)) {
            return row.label();
         }
      }

      return Component.literal(image);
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
