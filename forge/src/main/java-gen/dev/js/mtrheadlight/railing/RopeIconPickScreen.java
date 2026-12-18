package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.ui.LtedUi;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class RopeIconPickScreen extends Screen {
   private static final int ROW_H = 16;
   private static final int PREVIEW_W = 126;
   private final Screen parent;
   private final Consumer<ResourceLocation> onPick;
   private List<ResourceLocation> allImages = List.of();
   private String namespace;
   private String currentPath = "";
   private String query = "";
   private List<RopeIconPickScreen.Entry> entries = List.of();
   private ResourceLocation selected;
   private int scrollOffset;
   private boolean updatingSearch;
   private boolean draggingScrollBar;
   private int scrollGrab = -1;
   private EditBox searchField;
   private int pw;
   private int ph;
   private int left;
   private int top;
   private int listX;
   private int listY;
   private int listW;
   private int listH;
   private int previewX;
   private int previewY;
   private int previewW;
   private int previewH;

   public RopeIconPickScreen(Screen parent, Consumer<ResourceLocation> onPick) {
      super(Component.literal("\u9009\u62e9\u56fe\u6807"));
      this.parent = parent;
      this.onPick = onPick;
   }

   protected void init() {
      this.allImages = RopeIconCache.listAllImages();
      this.pw = Math.max(260, Math.min(380, this.width - 20));
      this.ph = Math.max(190, Math.min(290, this.height - 20));
      this.left = this.width / 2 - this.pw / 2;
      this.top = this.height / 2 - this.ph / 2;
      this.listX = this.left + 8;
      this.listY = this.top + 58;
      this.listH = Math.max(40, this.top + this.ph - 34 - this.listY);
      this.previewW = 126;
      this.previewX = this.left + this.pw - 8 - this.previewW;
      this.listW = Math.max(80, this.previewX - 6 - this.listX);
      this.previewY = this.listY;
      this.previewH = this.listH;
      this.searchField = new EditBox(this.font, this.left + 8, this.top + 36, this.pw - 16, 18, Component.literal("\u641c\u7d22\u56fe\u7247"));
      this.searchField.setMaxLength(128);
      this.searchField.setHint(Component.literal("\u641c\u7d22\uff1a\u56fe\u7247\u540d / \u547d\u540d\u7a7a\u95f4:\u8def\u5f84\uff08\u7a7a\u683c\u5206\u8bcd\uff09"));
      this.searchField.setValue(this.query);
      this.searchField.setResponder(this::onSearchChanged);
      this.addRenderableWidget(this.searchField);
      int btnY = this.top + this.ph - 28;
      this.addRenderableWidget(Button.builder(Component.literal("\u4e0a\u4e00\u7ea7"), (b) -> this.navigateUp()).bounds(this.left + 8, btnY, 50, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("\u6e05\u7a7a"), (b) -> {
         if (this.onPick != null) {
            this.onPick.accept((ResourceLocation)null);
         }

      }).bounds(this.left + 62, btnY, 46, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("\u786e\u5b9a"), (b) -> {
         if (this.selected != null) {
            this.pick(this.selected);
         }

      }).bounds(this.left + this.pw - 128, btnY, 58, 20).build());
      this.addRenderableWidget(Button.builder(Component.literal("\u53d6\u6d88"), (b) -> this.cancel()).bounds(this.left + this.pw - 66, btnY, 58, 20).build());
      this.rebuildEntries();
   }

   private void onSearchChanged(String value) {
      if (!this.updatingSearch) {
         this.query = value == null ? "" : value;
         this.scrollOffset = 0;
         this.rebuildEntries();
      }
   }

   private boolean isSearching() {
      return !this.query.trim().isEmpty();
   }

   private void clearSearch() {
      this.query = "";
      this.scrollOffset = 0;
      if (this.searchField != null && !this.searchField.getValue().isEmpty()) {
         this.updatingSearch = true;
         this.searchField.setValue("");
         this.updatingSearch = false;
      }

   }

   private void rebuildEntries() {
      List<RopeIconPickScreen.Entry> out = new ArrayList();
      String q = this.query.trim().toLowerCase(Locale.ROOT);
      if (!q.isEmpty()) {
         String[] words = q.split("\\s+");

         for(ResourceLocation id : this.allImages) {
            String searchable = id.toString().toLowerCase(Locale.ROOT);
            boolean matches = true;

            for(String word : words) {
               if (!searchable.contains(word)) {
                  matches = false;
                  break;
               }
            }

            if (matches) {
               out.add(new RopeIconPickScreen.Entry(id.toString(), false, id, id.getNamespace(), id.getPath()));
            }
         }
      } else if (this.namespace == null) {
         TreeSet<String> namespaces = new TreeSet();

         for(ResourceLocation id : this.allImages) {
            namespaces.add(id.getNamespace());
         }

         for(String ns : namespaces) {
            out.add(new RopeIconPickScreen.Entry(ns, true, (ResourceLocation)null, ns, ""));
         }
      } else {
         TreeSet<String> dirs = new TreeSet();
         TreeSet<String> files = new TreeSet();
         Map<String, ResourceLocation> byName = new HashMap();
         String prefix = this.currentPath.isEmpty() ? "" : this.currentPath + "/";

         for(ResourceLocation id : this.allImages) {
            if (id.getNamespace().equals(this.namespace)) {
               String path = id.getPath();
               if (path.startsWith(prefix)) {
                  String relative = path.substring(prefix.length());
                  if (!relative.isEmpty()) {
                     int slash = relative.indexOf(47);
                     if (slash >= 0) {
                        dirs.add(relative.substring(0, slash));
                     } else {
                        files.add(relative);
                        byName.put(relative, id);
                     }
                  }
               }
            }
         }

         for(String d : dirs) {
            String full = this.currentPath.isEmpty() ? d : this.currentPath + "/" + d;
            out.add(new RopeIconPickScreen.Entry(d, true, (ResourceLocation)null, this.namespace, full));
         }

         for(String f : files) {
            String full = this.currentPath.isEmpty() ? f : this.currentPath + "/" + f;
            out.add(new RopeIconPickScreen.Entry(f, false, (ResourceLocation)byName.get(f), this.namespace, full));
         }
      }

      this.entries = out;
      this.clampScroll();
   }

   private void navigateUp() {
      if (this.isSearching()) {
         this.clearSearch();
         this.rebuildEntries();
      } else if (this.namespace != null) {
         if (this.currentPath.isEmpty()) {
            this.namespace = null;
         } else {
            int slash = this.currentPath.lastIndexOf(47);
            this.currentPath = slash >= 0 ? this.currentPath.substring(0, slash) : "";
         }

         this.selected = null;
         this.scrollOffset = 0;
         this.rebuildEntries();
      }
   }

   private void handleEntryClick(RopeIconPickScreen.Entry entry) {
      if (entry.dir) {
         if (this.namespace == null) {
            this.namespace = entry.name;
            this.currentPath = "";
         } else {
            this.currentPath = entry.path;
         }

         this.selected = null;
         this.clearSearch();
         this.scrollOffset = 0;
         this.rebuildEntries();
      } else if (entry.id != null) {
         if (entry.id.equals(this.selected)) {
            this.pick(entry.id);
         } else {
            this.selected = entry.id;
         }
      }
   }

   private void pick(ResourceLocation id) {
      if (this.onPick != null) {
         this.onPick.accept(id);
      }

   }

   private void cancel() {
      if (this.minecraft != null) {
         this.minecraft.setScreen(this.parent);
      }

   }

   public void onClose() {
      this.cancel();
   }

   private int maxScroll() {
      return Math.max(0, this.entries.size() * 16 - Math.max(1, this.listH - 2));
   }

   private void clampScroll() {
      this.scrollOffset = Math.max(0, Math.min(this.maxScroll(), this.scrollOffset));
   }

   private boolean hitScrollBar(double mx, double my) {
      return this.maxScroll() > 0 && mx >= (double)(this.listX + this.listW - 8) && mx < (double)(this.listX + this.listW + 2) && my >= (double)(this.listY + 1) && my < (double)(this.listY + this.listH - 1);
   }

   private int scrollThumbH() {
      int trackH = this.listH - 2;
      return Math.max(14, (int)((long)trackH * (long)trackH / (long)Math.max(1, this.entries.size() * 16)));
   }

   private void applyScrollFromMouse(double my, int grab) {
      int trackH = this.listH - 2;
      int thumb = this.scrollThumbH();
      int track = Math.max(1, trackH - thumb);
      double py = grab < 0 ? my - (double)(this.listY + 1) - (double)thumb / 2.0D : my - (double)grab - (double)(this.listY + 1);
      this.scrollOffset = (int)Math.round(Math.max(0.0D, Math.min((double)track, py)) * (double)this.maxScroll() / (double)track);
      this.clampScroll();
   }

   private boolean inList(double mx, double my) {
      return mx >= (double)this.listX && mx < (double)(this.listX + this.listW) && my >= (double)(this.listY + 1) && my < (double)(this.listY + this.listH - 1);
   }

   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (button == 0 && this.hitScrollBar(mouseX, mouseY)) {
         int trackH = this.listH - 2;
         int thumb = this.scrollThumbH();
         int thumbY = this.listY + 1 + (int)((long)(trackH - thumb) * (long)this.scrollOffset / (long)Math.max(1, this.maxScroll()));
         this.scrollGrab = mouseY >= (double)thumbY && mouseY < (double)(thumbY + thumb) ? (int)(mouseY - (double)thumbY) : -1;
         this.draggingScrollBar = true;
         this.applyScrollFromMouse(mouseY, this.scrollGrab);
         return true;
      } else if (super.mouseClicked(mouseX, mouseY, button)) {
         return true;
      } else if (button != 0) {
         return false;
      } else {
         if (this.searchField != null) {
            this.searchField.setFocused(false);
         }

         if (mouseX >= (double)(this.left + 8) && mouseX < (double)(this.left + this.pw - 8) && mouseY >= (double)(this.top + 16) && mouseY < (double)(this.top + 32)) {
            this.navigateUp();
            return true;
         } else if (this.inList(mouseX, mouseY)) {
            int index = (int)((mouseY - (double)(this.listY + 1) + (double)this.scrollOffset) / 16.0D);
            if (index >= 0 && index < this.entries.size()) {
               this.handleEntryClick((RopeIconPickScreen.Entry)this.entries.get(index));
            }

            return true;
         } else {
            return false;
         }
      }
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
      if (this.draggingScrollBar) {
         this.applyScrollFromMouse(mouseY, this.scrollGrab);
         return true;
      } else {
         return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
      }
   }

   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (this.draggingScrollBar) {
         this.draggingScrollBar = false;
         return true;
      } else {
         return super.mouseReleased(mouseX, mouseY, button);
      }
   }

   public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
      if (this.inList(mouseX, mouseY)) {
         this.scrollOffset -= (int)Math.round(amount * 16.0D);
         this.clampScroll();
         return true;
      } else {
         return super.mouseScrolled(mouseX, mouseY, amount);
      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   private String pathText() {
      if (this.isSearching()) {
         return "\u641c\u7d22\uff1a" + this.query.trim() + "\uff08\u5168\u547d\u540d\u7a7a\u95f4\uff09";
      } else {
         return this.namespace == null ? "/ \u5168\u90e8\u547d\u540d\u7a7a\u95f4" : this.namespace + ":" + (this.currentPath.isEmpty() ? "" : "/" + this.currentPath);
      }
   }

   public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
      LtedUi.overlay(context, this.width, this.height);
      LtedUi.panel(context, this.left, this.top, this.pw, this.ph);
      context.drawCenteredString(this.font, this.title, this.width / 2, this.top + 6, -1);
      String countText = "\u5171 " + this.allImages.size() + " \u5f20";
      context.drawString(this.font, countText, this.left + this.pw - 8 - this.font.width(countText), this.top + 6, -7829368, false);
      context.fill(this.left + 8, this.top + 16, this.left + this.pw - 8, this.top + 32, -14803426);
      context.renderOutline(this.left + 8, this.top + 16, this.pw - 16, 16, -10066330);
      context.drawString(this.font, this.font.plainSubstrByWidth(this.pathText(), this.pw - 22), this.left + 11, this.top + 20, -6697729, false);
      context.fill(this.listX, this.listY, this.listX + this.listW, this.listY + this.listH, -15329770);
      context.renderOutline(this.listX, this.listY, this.listW, this.listH, -10066330);
      this.clampScroll();
      context.enableScissor(this.listX + 1, this.listY + 1, this.listX + this.listW - 1, this.listY + this.listH - 1);
      boolean overList = this.inList((double)mouseX, (double)mouseY);
      int hoverIndex = overList ? (mouseY - (this.listY + 1) + this.scrollOffset) / 16 : -1;
      int first = this.scrollOffset / 16;
      int visible = this.listH / 16 + 2;

      for(int i = first; i < Math.min(this.entries.size(), first + visible); ++i) {
         RopeIconPickScreen.Entry entry = (RopeIconPickScreen.Entry)this.entries.get(i);
         int rowY = this.listY + 1 + (i - first) * 16 - (this.scrollOffset - first * 16);
         int rowBottom = rowY + 16;
         if (rowBottom > this.listY + 1 && rowY < this.listY + this.listH - 1) {
            boolean isSelected = !entry.dir && entry.id != null && entry.id.equals(this.selected);
            if (isSelected) {
               context.fill(this.listX + 1, rowY, this.listX + this.listW - 1, rowBottom, -14005638);
            } else if (i == hoverIndex) {
               context.fill(this.listX + 1, rowY, this.listX + this.listW - 1, rowBottom, -14535868);
            } else if ((i & 1) == 1) {
               context.fill(this.listX + 1, rowY, this.listX + this.listW - 1, rowBottom, 285212671);
            }

            String label = entry.dir ? "[" + entry.name + "]" : entry.name;
            int color = entry.dir ? -7811841 : (isSelected ? -1 : -2236963);
            context.drawString(this.font, this.font.plainSubstrByWidth(label, this.listW - 10), this.listX + 5, rowY + 4, color, false);
         }
      }

      if (this.entries.isEmpty()) {
         String msg = this.isSearching() ? "\u6ca1\u6709\u5339\u914d\u7684\u56fe\u7247" : (this.namespace == null ? "\u6ca1\u6709\u5df2\u52a0\u8f7d\u7684\u56fe\u7247" : "\u5f53\u524d\u76ee\u5f55\u6ca1\u6709\u56fe\u7247");
         context.drawCenteredString(this.font, msg, this.listX + this.listW / 2, this.listY + Math.max(8, this.listH / 2 - 4), -8947849);
      }

      context.disableScissor();
      int maxScroll = this.maxScroll();
      if (maxScroll > 0) {
         int trackH = this.listH - 2;
         int thumbH = this.scrollThumbH();
         int thumbY = this.listY + 1 + (int)((long)(trackH - thumbH) * (long)this.scrollOffset / (long)maxScroll);
         context.fill(this.listX + this.listW - 5, this.listY + 1, this.listX + this.listW - 1, this.listY + this.listH - 1, -15724528);
         context.fill(this.listX + this.listW - 5, thumbY, this.listX + this.listW - 1, thumbY + thumbH, -10066330);
      }

      context.fill(this.previewX, this.previewY, this.previewX + this.previewW, this.previewY + this.previewH, -15724528);
      context.renderOutline(this.previewX, this.previewY, this.previewW, this.previewH, -10066330);
      if (this.selected == null) {
         context.drawCenteredString(this.font, "\u5355\u51fb\u56fe\u7247", this.previewX + this.previewW / 2, this.previewY + this.previewH / 2 - 14, -8947849);
         context.drawCenteredString(this.font, "\u9884\u89c8\u540e\u518d\u786e\u5b9a", this.previewX + this.previewW / 2, this.previewY + this.previewH / 2 - 2, -8947849);
      } else {
         String source = this.selected.toString();
         ResourceLocation frame = RopeIconCache.frameOf(source, System.currentTimeMillis());
         double aspect = RopeIconCache.pixelAspect(source);
         if (!(aspect > 0.0D) || !Double.isFinite(aspect)) {
            aspect = 1.0D;
         }

         int boxW = Math.max(1, this.previewW - 12);
         int boxH = Math.max(1, this.previewH - 38);
         int drawW;
         int drawH;
         if ((double)boxW / (double)boxH > aspect) {
            drawH = boxH;
            drawW = Math.max(1, (int)Math.round((double)boxH * aspect));
         } else {
            drawW = boxW;
            drawH = Math.max(1, (int)Math.round((double)boxW / aspect));
         }

         int px = this.previewX + (this.previewW - drawW) / 2;
         int py = this.previewY + 6 + (boxH - drawH) / 2;
         if (frame != null) {
            context.fill(px - 1, py - 1, px + drawW + 1, py + drawH + 1, -12303292);
            context.blit(frame, px, py, 0.0F, 0.0F, drawW, drawH, drawW, drawH);
         } else {
            context.drawCenteredString(this.font, "\u65e0\u6cd5\u9884\u89c8", this.previewX + this.previewW / 2, py + drawH / 2 - 4, -21931);
         }

         String name = this.font.plainSubstrByWidth(source, this.previewW - 10);
         context.drawString(this.font, name, this.previewX + 5, this.previewY + this.previewH - 24, -3355444, false);
         context.drawString(this.font, "\u518d\u70b9\u4e00\u6b21 / \u786e\u5b9a \u5e94\u7528", this.previewX + 5, this.previewY + this.previewH - 13, -7811960, false);
      }

      super.render(context, mouseX, mouseY, delta);
   }

   private static final class Entry {
      final String name;
      final boolean dir;
      final ResourceLocation id;
      final String namespace;
      final String path;

      Entry(String name, boolean dir, ResourceLocation id, String namespace, String path) {
         this.name = name;
         this.dir = dir;
         this.id = id;
         this.namespace = namespace;
         this.path = path;
      }
   }
}
