// 外观颜色：选择具体车站 / 线路的界面（风格与广告选择页一致：深色滚动列表 + 取消）。
package dev.js.mtrheadlight;
import dev.js.mtrheadlight.ui.LtedButton;
import dev.js.mtrheadlight.ui.LtedUi;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import mtr.client.ClientCache;
import mtr.client.ClientData;
import mtr.data.Route;
import mtr.data.Station;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** 车站 / 线路单选列表；点一行就选中并回到取色页。 */
public final class ColorTargetSelectScreen extends Screen {

    /** 一项：id、显示名、0xRRGGBB 颜色。 */
    public interface OnPick {
        void pick(long id, int rgb);
    }

    private record Target(long id, String name, int rgb) {
    }

    private static final int SIDE = 20;
    private static final int LIST_TOP = 44;
    private static final int ROW_H = 20;
    private static final int PITCH = 22;
    private static final int PAD = 2;
    private static final int DONE_W = 144;

    private final Screen parent;
    private final boolean stationMode;
    private final long currentId;
    private final OnPick onPick;
    private final List<Target> rows = new ArrayList<>();

    private int winX;
    private int winY;
    private int winW;
    private int winH;
    private int maxScroll;
    private int scroll;
    private boolean dragging;
    private int grab = -1;

    public ColorTargetSelectScreen(final Screen parent, final boolean stationMode,
                                   final long currentId, final OnPick onPick) {
        super(Text.translatable(stationMode ? "screen.mtrlte.color_station_select"
                : "screen.mtrlte.color_line_select"));
        this.parent = parent;
        this.stationMode = stationMode;
        this.currentId = currentId;
        this.onPick = onPick;
        buildRows();
    }

    private void buildRows() {
        this.rows.clear();
        try {
            if (this.stationMode) {
                for (final Station station : ClientData.STATIONS) {
                    if (station == null) {
                        continue;
                    }
                    int rgb = station.color & 0xFFFFFF;
                    if (rgb == 0) {
                        rgb = fallbackStationColor(station.id);
                    }
                    if (rgb == 0) {
                        continue;
                    }
                    this.rows.add(new Target(station.id, nameOr(station.name), rgb));
                }
            } else {
                for (final Route route : ClientData.ROUTES) {
                    if (route == null || route.isHidden) {
                        continue;
                    }
                    final int rgb = route.color & 0xFFFFFF;
                    if (rgb == 0) {
                        continue;
                    }
                    this.rows.add(new Target(route.id, nameOr(route.name), rgb));
                }
            }
        } catch (final Throwable ignored) {
            // 没装 MTR 或数据还没同步：列表为空，下面显示空状态
        }
        this.rows.sort(Comparator.comparing(Target::name, String.CASE_INSENSITIVE_ORDER));
    }

    private static String nameOr(final String name) {
        return name == null || name.isBlank() ? "?" : name;
    }

    /** 车站没设专属色时，取服务该站的第一条非 0 线路色（和 PoleColors 同一规则）。 */
    private static int fallbackStationColor(final long stationId) {
        try {
            final ClientCache cache = ClientData.DATA_CACHE;
            if (cache == null) {
                return 0;
            }
            final var map = cache.stationIdToRoutes.get(Long.valueOf(stationId));
            if (map == null) {
                return 0;
            }
            final List<Integer> keys = new ArrayList<>(map.keySet());
            keys.sort(Integer::compareTo);
            for (final Integer key : keys) {
                if (key != null && (key.intValue() & 0xFFFFFF) != 0) {
                    return key.intValue() & 0xFFFFFF;
                }
            }
        } catch (final Throwable ignored) {
            // 取不到就用 0
        }
        return 0;
    }

    @Override
    protected void init() {
        this.winW = Math.max(120, this.width - SIDE * 2);
        this.winX = (this.width - this.winW) / 2;
        this.winY = LIST_TOP;
        this.winH = Math.max(60, this.height - this.winY - 48);
        final int contentH = PAD * 2 + Math.max(1, this.rows.size()) * PITCH;
        this.maxScroll = Math.max(0, contentH - this.winH);
        this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));
        this.addDrawableChild(LtedButton.of(Text.translatable("btn.cancel"), b -> back())
                .dimensions(this.width / 2 - DONE_W / 2, this.height - 40, DONE_W, ROW_H).build());
    }

    @Override public void close() { back(); }

    private void back() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    private boolean scrollable() {
        return this.maxScroll > 0;
    }

    private int thumbH() {
        final int view = Math.max(1, this.winH - PAD * 2);
        final int total = Math.max(1, PAD * 2 + Math.max(1, this.rows.size()) * PITCH);
        return Math.max(12, view * view / total);
    }

    private void applyScroll(final double my, final int g) {
        final int innerH = Math.max(1, this.winH - PAD * 2);
        final int thumb = this.thumbH();
        final int track = Math.max(1, innerH - thumb);
        final double py = g < 0 ? my - (this.winY + PAD) - thumb / 2.0 : my - g - (this.winY + PAD);
        this.scroll = Math.max(0, Math.min(this.maxScroll,
                (int) Math.round(Math.max(0, Math.min(track, py)) * this.maxScroll / (double) track)));
    }

    private boolean hitScrollbar(final double mx, final double my) {
        if (!scrollable()) {
            return false;
        }
        final int trackX = this.winX + this.winW - 7;
        return mx >= trackX - 2 && mx <= trackX + 9 && my >= this.winY && my < this.winY + this.winH;
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (button == 0 && hitScrollbar(mouseX, mouseY)) {
            final int innerH = this.winH - PAD * 2;
            final int thumb = this.thumbH();
            final int thumbY = this.winY + PAD + (innerH - thumb) * this.scroll / Math.max(1, this.maxScroll);
            this.grab = (mouseY >= thumbY && mouseY < thumbY + thumb) ? (int) (mouseY - thumbY) : -1;
            this.dragging = true;
            applyScroll(mouseY, this.grab);
            return true;
        }
        if (button == 0 && mouseX >= this.winX && mouseX < this.winX + this.winW
                && mouseY >= this.winY + PAD && mouseY < this.winY + this.winH - PAD) {
            final int rel = (int) (mouseY - (this.winY + PAD) + this.scroll);
            if (rel >= 0) {
                final int idx = rel / PITCH;
                final int rowTop = this.winY + PAD + idx * PITCH - this.scroll;
                if (idx < this.rows.size() && mouseY >= rowTop && mouseY < rowTop + ROW_H) {
                    final Target t = this.rows.get(idx);
                    this.onPick.pick(t.id(), t.rgb());
                    back();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button,
                                final double deltaX, final double deltaY) {
        if (this.dragging) {
            applyScroll(mouseY, this.grab);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (this.dragging) {
            this.dragging = false;
            this.grab = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double amount) {
        if (scrollable() && mouseX >= this.winX && mouseX < this.winX + this.winW
                && mouseY >= this.winY && mouseY < this.winY + this.winH) {
            this.scroll = Math.max(0, Math.min(this.maxScroll,
                    this.scroll - (int) Math.signum(amount) * PITCH));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context,width,height);
        LtedUi.panel(context,winX-8,3,winW+16,height-6);
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 10, 0xFFFFFF);

        Target current = null;
        for (final Target t : this.rows) {
            if (t.id() == this.currentId) {
                current = t;
                break;
            }
        }
        if (current != null) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("screen.mtrlte.color_select.current", current.name()),
                    this.width / 2, 24, LtedUi.ARGB_LIGHT_GRAY);
        }

        final int x = this.winX;
        final int y = this.winY;
        final int w = this.winW;
        final int h = this.winH;
        final int innerTop = y + PAD;
        final int innerBottom = y + h - PAD;
        context.fill(x, y, x + w, y + h, LtedUi.FIELD);
        context.drawBorder(x, y, w, h, LtedUi.ARGB_GRAY);
        if (this.rows.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable(this.stationMode ? "screen.mtrlte.color_select.empty_station"
                            : "screen.mtrlte.color_select.empty_line"),
                    this.width / 2, y + h / 2 - 4, LtedUi.ARGB_LIGHT_GRAY);
            return;
        }
        context.enableScissor(x + 1, innerTop, x + w - 1, innerBottom);
        final int textMax = w - (scrollable() ? 44 : 34) - 18;
        final boolean inWindow = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        for (int i = 0; i < this.rows.size(); i++) {
            final int rowTop = innerTop + i * PITCH - this.scroll;
            if (rowTop + ROW_H <= innerTop || rowTop >= innerBottom) {
                continue;
            }
            final Target row = this.rows.get(i);
            final boolean selected = row.id() == this.currentId;
            final boolean hovered = inWindow && mouseY >= Math.max(rowTop, innerTop)
                    && mouseY < Math.min(rowTop + ROW_H, innerBottom);
            if (hovered || selected) {
                context.fill(x + 1, rowTop, x + w - (scrollable() ? 7 : 1), rowTop + ROW_H,
                        selected ? 0x33FFFFFF : 0x22FFFFFF);
            }
            // 颜色块
            context.fill(x + 4, rowTop + 5, x + 14, rowTop + 15, 0xFF000000 | row.rgb());
            context.drawBorder(x + 4, rowTop + 5, 10, 10, LtedUi.ARGB_LIGHT_GRAY);
            final String text = this.textRenderer.trimToWidth(
                    (selected ? "▶ " : "") + row.name(), textMax);
            context.drawTextWithShadow(this.textRenderer, Text.literal(text), x + 20, rowTop + 6,
                    selected ? 0xFFFFFFFF : LtedUi.ARGB_LIGHT_GRAY);
        }
        context.disableScissor();

        if (scrollable()) {
            final int trackX = x + w - 7;
            final int trackH = Math.max(1, innerBottom - innerTop);
            context.fill(trackX, innerTop, trackX + 6, innerTop + trackH, 0x40FFFFFF);
            final int thumbH = this.thumbH();
            final int thumbY = innerTop + (trackH - thumbH) * this.scroll / Math.max(1, this.maxScroll);
            context.fill(trackX, thumbY, trackX + 6, thumbY + thumbH, LtedUi.ARGB_LIGHT_GRAY);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
