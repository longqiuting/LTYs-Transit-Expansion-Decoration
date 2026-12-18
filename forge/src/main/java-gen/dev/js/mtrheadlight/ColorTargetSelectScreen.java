package dev.js.mtrheadlight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.client.ClientCache.ColorNameTuple;
import mtr.data.Route;
import mtr.data.Station;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ColorTargetSelectScreen extends Screen {
   private static final int SIDE = 20;
   private static final int LIST_TOP = 44;
   private static final int ROW_H = 20;
   private static final int PITCH = 22;
   private static final int PAD = 2;
   private static final int DONE_W = 144;
   private final Screen parent;
   private final boolean stationMode;
   private final long currentId;
   private final ColorTargetSelectScreen.OnPick onPick;
   private final List<ColorTargetSelectScreen.Target> rows = new ArrayList();
   private int winX;
   private int winY;
   private int winW;
   private int winH;
   private int maxScroll;
   private int scroll;
   private boolean dragging;
   private int grab = -1;

   public ColorTargetSelectScreen(Screen parent, boolean stationMode, long currentId, ColorTargetSelectScreen.OnPick onPick) {
      super(Component.translatable(stationMode ? "screen.mtrlte.color_station_select" : "screen.mtrlte.color_line_select"));
      this.parent = parent;
      this.stationMode = stationMode;
      this.currentId = currentId;
      this.onPick = onPick;
      this.buildRows();
   }

   private void buildRows() {
      this.rows.clear();

      try {
         if (this.stationMode) {
            for(Station station : ClientData.STATIONS) {
               if (station != null) {
                  int rgb = station.color & 16777215;
                  if (rgb == 0) {
                     rgb = fallbackStationColor(station.id);
                  }

                  if (rgb != 0) {
                     this.rows.add(new ColorTargetSelectScreen.Target(station.id, nameOr(station.name), rgb));
                  }
               }
            }
         } else {
            for(Route route : ClientData.ROUTES) {
               if (route != null && !route.isHidden) {
                  int rgb = route.color & 16777215;
                  if (rgb != 0) {
                     this.rows.add(new ColorTargetSelectScreen.Target(route.id, nameOr(route.name), rgb));
                  }
               }
            }
         }
      } catch (Throwable var4) {
      }

      this.rows.sort(Comparator.comparing(ColorTargetSelectScreen.Target::name, String.CASE_INSENSITIVE_ORDER));
   }

   private static String nameOr(String name) {
      return name != null && !name.isBlank() ? name : "?";
   }

   private static int fallbackStationColor(long stationId) {
      try {
         ClientCache cache = ClientData.DATA_CACHE;
         if (cache == null) {
            return 0;
         }

         Map<Integer, ColorNameTuple> map = (Map)cache.stationIdToRoutes.get(stationId);
         if (map == null) {
            return 0;
         }

         List<Integer> keys = new ArrayList(map.keySet());
         keys.sort(Integer::compareTo);

         for(Integer key : keys) {
            if (key != null && (key & 16777215) != 0) {
               return key & 16777215;
            }
         }
      } catch (Throwable var7) {
      }

      return 0;
   }

   protected void init() {
      this.winW = Math.max(120, this.width - 40);
      this.winX = (this.width - this.winW) / 2;
      this.winY = 44;
      this.winH = Math.max(60, this.height - this.winY - 48);
      int contentH = 4 + Math.max(1, this.rows.size()) * 22;
      this.maxScroll = Math.max(0, contentH - this.winH);
      this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));
      this.addRenderableWidget(Button.builder(Component.translatable("btn.cancel"), (b) -> this.back()).bounds(this.width / 2 - 72, this.height - 40, 144, 20).build());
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
      int total = Math.max(1, 4 + Math.max(1, this.rows.size()) * 22);
      return Math.max(12, view * view / total);
   }

   private void applyScroll(double my, int g) {
      int innerH = Math.max(1, this.winH - 4);
      int thumb = this.thumbH();
      int track = Math.max(1, innerH - thumb);
      double py = g < 0 ? my - (double)(this.winY + 2) - (double)thumb / 2.0D : my - (double)g - (double)(this.winY + 2);
      this.scroll = Math.max(0, Math.min(this.maxScroll, (int)Math.round(Math.max(0.0D, Math.min((double)track, py)) * (double)this.maxScroll / (double)track)));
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
         this.grab = mouseY >= (double)thumbY && mouseY < (double)(thumbY + thumb) ? (int)(mouseY - (double)thumbY) : -1;
         this.dragging = true;
         this.applyScroll(mouseY, this.grab);
         return true;
      } else {
         if (button == 0 && mouseX >= (double)this.winX && mouseX < (double)(this.winX + this.winW) && mouseY >= (double)(this.winY + 2) && mouseY < (double)(this.winY + this.winH - 2)) {
            int rel = (int)(mouseY - (double)(this.winY + 2) + (double)this.scroll);
            if (rel >= 0) {
               int idx = rel / 22;
               int rowTop = this.winY + 2 + idx * 22 - this.scroll;
               if (idx < this.rows.size() && mouseY >= (double)rowTop && mouseY < (double)(rowTop + 20)) {
                  ColorTargetSelectScreen.Target t = (ColorTargetSelectScreen.Target)this.rows.get(idx);
                  this.onPick.pick(t.id(), t.rgb());
                  this.back();
                  return true;
               }
            }
         }

         return super.mouseClicked(mouseX, mouseY, button);
      }
   }

   public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
      if (this.dragging) {
         this.applyScroll(mouseY, this.grab);
         return true;
      } else {
         return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
      }
   }

   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (this.dragging) {
         this.dragging = false;
         this.grab = -1;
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
      ColorTargetSelectScreen.Target current = null;

      for(ColorTargetSelectScreen.Target t : this.rows) {
         if (t.id() == this.currentId) {
            current = t;
            break;
         }
      }

      if (current != null) {
         context.drawCenteredString(this.font, Component.translatable("screen.mtrlte.color_select.current", new Object[]{current.name()}), this.width / 2, 24, -5592406);
      }

      int x = this.winX;
      int y = this.winY;
      int w = this.winW;
      int h = this.winH;
      int innerTop = y + 2;
      int innerBottom = y + h - 2;
      context.fill(x, y, x + w, y + h, -15461356);
      context.renderOutline(x, y, w, h, -11184811);
      if (this.rows.isEmpty()) {
         context.drawCenteredString(this.font, Component.translatable(this.stationMode ? "screen.mtrlte.color_select.empty_station" : "screen.mtrlte.color_select.empty_line"), this.width / 2, y + h / 2 - 4, -5592406);
      } else {
         context.enableScissor(x + 1, innerTop, x + w - 1, innerBottom);
         int textMax = w - (this.scrollable() ? 44 : 34) - 18;
         boolean inWindow = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;

         for(int i = 0; i < this.rows.size(); ++i) {
            int rowTop = innerTop + i * 22 - this.scroll;
            if (rowTop + 20 > innerTop && rowTop < innerBottom) {
               ColorTargetSelectScreen.Target row = (ColorTargetSelectScreen.Target)this.rows.get(i);
               boolean selected = row.id() == this.currentId;
               boolean hovered = inWindow && mouseY >= Math.max(rowTop, innerTop) && mouseY < Math.min(rowTop + 20, innerBottom);
               if (hovered || selected) {
                  context.fill(x + 1, rowTop, x + w - (this.scrollable() ? 7 : 1), rowTop + 20, selected ? 872415231 : 587202559);
               }

               context.fill(x + 4, rowTop + 5, x + 14, rowTop + 15, -16777216 | row.rgb());
               context.renderOutline(x + 4, rowTop + 5, 10, 10, -6645094);
               String text = this.font.plainSubstrByWidth((selected ? "\u25b6 " : "") + row.name(), textMax);
               context.drawString(this.font, Component.literal(text), x + 20, rowTop + 6, selected ? -1 : -5592406);
            }
         }

         context.disableScissor();
         if (this.scrollable()) {
            int trackX = x + w - 7;
            int trackH = Math.max(1, innerBottom - innerTop);
            context.fill(trackX, innerTop, trackX + 6, innerTop + trackH, 1090519039);
            int thumbH = this.thumbH();
            int thumbY = innerTop + (trackH - thumbH) * this.scroll / Math.max(1, this.maxScroll);
            context.fill(trackX, thumbY, trackX + 6, thumbY + thumbH, -4210753);
         }

      }
   }

   public boolean isPauseScreen() {
      return false;
   }

   public interface OnPick {
      void pick(long var1, int var3);
   }

   private static record Target(long id, String name, int rgb) {
   }
}
