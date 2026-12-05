package dev.js.mtrheadlight.xiamen.pids;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.compat.ButtonWidgetBuilder;
import dev.js.mtrheadlight.compat.GuiText;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 「选择单张广告」—— 从 {@link PidsXiamenConfigScreen} 的「单张广告…」进来。
 *
 * <p>挑一张图，只播它、不轮播；和「选择广告」（分类页）互斥 —— 挑了单张会把分类清空
 * （见 {@link PidsXiamenBlockEntity#setAdImage(String)}），选「不指定（按分类）」就回到分类那一套。
 *
 * <p>数据怎么回去：先改客户端这份方块实体（屏上立刻变），再发 {@link PidsXiamenNet#sendAdImage}
 * （C2S，服务端 setAdImage + setChanged + syncData），然后关回父界面。
 */
public final class PidsXiamenAdImageScreen extends Screen {

   /** 标题（y=10）+ 当前选择（y=24）之下再起列表。 */
   private static final int LIST_TOP = 40;
   private static final int ROW_H = 20;
   private static final int PITCH = 24;
   private static final int SIDE = 20;
   private static final int PAGER_W = 56;
   private static final int DONE_W = 144;

   /** 一行 = 一张可选的广告；{@code image} 空串 = 「不指定（按分类）」。 */
   private static record Row(String image, Component label) {
   }

   private final Screen parent;
   private final BlockPos dataPos;
   private final List<Row> rows = new ArrayList();
   /** 打开时方块实体里的那张单张广告（空串 = 没挑）；只用来在行首画 ▸。 */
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
      return Component.translatable(key, args);
   }

   // ------------------------------------------------------------------ 读

   /** 这块屏当前挑的是哪张（读不到就当没挑）。 */
   private void readCurrent() {
      try {
         Minecraft client = Minecraft.getInstance();
         if (client != null && client.level != null) {
            if (client.level.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
               this.current = pids.getAdImage();
            }
         }
      } catch (Throwable var2) {
         LteLog.LOGGER.debug("[lte] xiamen pids: could not read the advertisement image", var2);
      }

   }

   /** 第一行 = 清除；后面每张广告一行（allAds() 已按图片去重）。 */
   private void buildRows() {
      this.rows.clear();
      this.rows.add(new Row("", tr("btn.pids_ad_image.clear")));

      try {
         for(PidsXiamenAds.Ad ad : PidsXiamenAds.allAds()) {
            if (ad != null && ad.image() != null) {
               String image = ad.image().toString();
               Component label = ad.text() != null && !ad.text().getString().isBlank() ? ad.text() : Component.literal(image);
               this.rows.add(new Row(image, label));
            }
         }
      } catch (Throwable var4) {
         LteLog.LOGGER.warn("[lte] xiamen pids: could not list the advertisements", var4);
      }

   }

   // ------------------------------------------------------------------ 布局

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
         Row row = (Row)this.rows.get(i);
         Component label = row.image().equals(this.current) ? tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", row.label()) : row.label();
         this.addRenderableWidget(ButtonWidgetBuilder.create(label, (b) -> this.pick(row.image())).dimensions(20, y, this.listW, 20).build());
         y += 24;
      }

      this.addRenderableWidget(ButtonWidgetBuilder.create(tr("gui.done"), (b) -> this.back()).dimensions(this.width / 2 - 72, doneY, 144, 20).build());
      if (pages > 1) {
         Button prev = ButtonWidgetBuilder.create(tr("gui.mtrlte.pids_xiamen.page_prev"), (b) -> this.turnPage(-1)).dimensions(20, pagerY, 56, 20).build();
         prev.active = this.page > 0;
         this.addRenderableWidget(prev);
         Button next = ButtonWidgetBuilder.create(tr("gui.mtrlte.pids_xiamen.page_next"), (b) -> this.turnPage(1)).dimensions(this.width - 20 - 56, pagerY, 56, 20).build();
         next.active = this.page < pages - 1;
         this.addRenderableWidget(next);
      }

   }

   private void turnPage(int delta) {
      this.page = Math.max(0, this.page + delta);
      this.rebuildWidgets();
   }

   // ------------------------------------------------------------------ 存

   /** 选这一张（空串 = 取消）：先改客户端这份，再发给服务端，然后回父界面。 */
   private void pick(String image) {
      this.current = image == null ? "" : image;

      try {
         Minecraft client = Minecraft.getInstance();
         if (client != null && client.level != null && client.level.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
            pids.setAdImage(this.current);
         }
      } catch (Throwable var3) {
         LteLog.LOGGER.debug("[lte] xiamen pids: could not apply the advertisement image locally", var3);
      }

      PidsXiamenNet.sendAdImage(this.dataPos, this.current);
      this.back();
   }

   private void back() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }

   }

   // ------------------------------------------------------------------ 画

   public void render(PoseStack matrices, int mouseX, int mouseY, float delta) {
      this.renderBackground(matrices);
      super.render(matrices, mouseX, mouseY, delta);
      GuiText.drawCenteredWithShadow(matrices, this.font, this.title, this.width / 2, 10, 16777215);
      Component now = this.current.isEmpty() ? tr("btn.pids_ad_image.clear") : this.labelOf(this.current);
      GuiText.drawCenteredWithShadow(matrices, this.font, tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", now), this.width / 2, 24, this.current.isEmpty() ? 9474192 : 11579568);
   }

   /** 当前那张的可读名字（列表里找；找不到就用 id 本身）。 */
   private Component labelOf(String image) {
      for(Row row : this.rows) {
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
}
