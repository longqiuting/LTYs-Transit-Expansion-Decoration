// 单张广告选择页：一块屏只播这一张（不轮播），选完立刻回到刷子界面。
package dev.js.mtrheadlight.xiamen.pids;

import java.util.ArrayList;
import java.util.List;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * 「选择单张广告」—— 从 {@link PidsXiamenConfigScreen} 的「单张广告…」进来。
 *
 * <p>列表采用与 LTED 仪表板相同的固定高度内部滚动窗口（深色底、勾选列、可拖动滚动条、滚轮）。
 */
public final class PidsXiamenAdImageScreen extends Screen {

    private static final Identifier OPTIONS_BACKGROUND =
            new Identifier("textures/gui/options_background.png");

    private static final int SIDE = 20;
    private static final int LIST_TOP = 44;
    private static final int ROW_H = 20;
    private static final int PITCH = 22;
    private static final int LIST_MAX_H = 114;
    private static final int LIST_PAD = 2;
    private static final int DONE_W = 144;

    /** 一行 = 一张可选的广告；{@code image} 空串 = 「不指定（按分类）」。 */
    private record Row(String image, Text label) {
    }

    private final Screen parent;
    private final BlockPos dataPos;
    private final List<Row> rows = new ArrayList<>();

    /** 打开时方块实体里的那张单张广告（空串 = 没挑）；只用来在行首画勾。 */
    private String current = "";

    private int winX;
    private int winY;
    private int winW;
    private int winH = LIST_MAX_H;
    private int maxScroll;
    private int scroll;
    private boolean draggingScroll;
    private int scrollGrab = -1;

    public PidsXiamenAdImageScreen(final Screen parent, final BlockPos dataPos) {
        super(tr("screen.mtrlte.pids_ad_image"));
        this.parent = parent;
        this.dataPos = dataPos;
        readCurrent();
        buildRows();
    }

    private static MutableText tr(final String key, final Object... args) {
        return Text.translatable(key, args);
    }

    // ------------------------------------------------------------------ 读

    /** 这块屏当前挑的是哪张（读不到就当没挑）。 */
    private void readCurrent() {
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client == null || client.world == null) {
                return;
            }
            if (client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                this.current = pids.getAdImage();
            }
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not read the advertisement image", t);
        }
    }

    /** 第一行 = 清除；后面每张广告一行（{@code allAds()} 已按图片去重）。 */
    private void buildRows() {
        this.rows.clear();
        this.rows.add(new Row("", tr("btn.pids_ad_image.clear")));
        try {
            for (final PidsXiamenAds.Ad ad : PidsXiamenAds.allAds()) {
                if (ad == null || ad.image() == null) {
                    continue;
                }
                final String image = ad.image().toString();
                final Text label = ad.text() == null || ad.text().getString().isBlank()
                        ? Text.literal(image) : ad.text();
                this.rows.add(new Row(image, label));
            }
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] xiamen pids: could not list the advertisements", t);
        }
    }

    // ------------------------------------------------------------------ 布局

    @Override
    protected void init() {
        this.winW = Math.max(120, this.width - SIDE * 2);
        this.winX = (this.width - this.winW) / 2;
        this.winY = LIST_TOP;
        // 列表窗口向下铺满到取消按钮上方，不再固定 114 高导致底下空一半
        this.winH = Math.max(60, this.height - this.winY - 48);
        final int contentH = LIST_PAD * 2 + Math.max(1, this.rows.size()) * PITCH;
        this.maxScroll = Math.max(0, contentH - this.winH);
        this.scroll = Math.max(0, Math.min(this.scroll, this.maxScroll));

        final int doneY = this.height - 40;
        this.addDrawableChild(ButtonWidget.builder(tr("btn.cancel"), b -> back())
                .dimensions(this.width / 2 - DONE_W / 2, doneY, DONE_W, ROW_H).build());
    }

    // ------------------------------------------------------------------ 存

    /** 选这一张（空串 = 取消）：先改客户端这份，再发给服务端，然后回父界面。 */
    private void pick(final String image) {
        this.current = image == null ? "" : image;
        try {
            final MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.world != null
                    && client.world.getBlockEntity(this.dataPos) instanceof PidsXiamenBlockEntity pids) {
                pids.setAdImage(this.current);
            }
        } catch (Throwable t) {
            LteLog.LOGGER.debug("[lte] xiamen pids: could not apply the advertisement image locally", t);
        }
        PidsXiamenNet.sendAdImage(this.dataPos, this.current);
        back();
    }

    private void back() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    // ------------------------------------------------------------------ 滚动

    private boolean scrollable() {
        return this.maxScroll > 0;
    }

    private int thumbH() {
        final int view = Math.max(1, this.winH - LIST_PAD * 2);
        return Math.max(12, view * view / Math.max(1, LIST_PAD * 2 + Math.max(1, this.rows.size()) * PITCH));
    }

    private void applyScrollFromMouse(final double my, final int grab) {
        final int innerH = Math.max(1, this.winH - LIST_PAD * 2);
        final int thumb = this.thumbH();
        final int track = Math.max(1, innerH - thumb);
        final double py = grab < 0 ? my - (this.winY + LIST_PAD) - thumb / 2.0 : my - grab - (this.winY + LIST_PAD);
        final int v = (int) Math.round(Math.max(0, Math.min(track, py)) * this.maxScroll / (double) track);
        this.scroll = Math.max(0, Math.min(this.maxScroll, v));
    }

    private boolean hitScrollbar(final double mx, final double my) {
        if (!this.scrollable()) {
            return false;
        }
        final int trackX = this.winX + this.winW - 7;
        return mx >= trackX - 2 && mx <= trackX + 9 && my >= this.winY && my < this.winY + this.winH;
    }

    // ------------------------------------------------------------------ 输入

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (button == 0 && this.hitScrollbar(mouseX, mouseY)) {
            final int innerH = this.winH - LIST_PAD * 2;
            final int thumb = this.thumbH();
            final int thumbY = this.winY + LIST_PAD + (innerH - thumb) * this.scroll / Math.max(1, this.maxScroll);
            this.scrollGrab = (mouseY >= thumbY && mouseY < thumbY + thumb) ? (int) (mouseY - thumbY) : -1;
            this.draggingScroll = true;
            this.applyScrollFromMouse(mouseY, this.scrollGrab);
            return true;
        }
        if (button == 0 && mouseX >= this.winX && mouseX < this.winX + this.winW
                && mouseY >= this.winY + LIST_PAD && mouseY < this.winY + this.winH - LIST_PAD) {
            final int rel = (int) (mouseY - (this.winY + LIST_PAD) + this.scroll);
            if (rel >= 0) {
                final int idx = rel / PITCH;
                final int rowTop = this.winY + LIST_PAD + idx * PITCH - this.scroll;
                if (idx < this.rows.size() && mouseY >= rowTop && mouseY < rowTop + ROW_H) {
                    this.pick(this.rows.get(idx).image());
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double deltaX,
                                final double deltaY) {
        if (this.draggingScroll) {
            this.applyScrollFromMouse(mouseY, this.scrollGrab);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (this.draggingScroll) {
            this.draggingScroll = false;
            this.scrollGrab = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double amount) {
        if (this.scrollable() && mouseX >= this.winX && mouseX < this.winX + this.winW
                && mouseY >= this.winY && mouseY < this.winY + this.winH) {
            this.scroll = Math.max(0, Math.min(this.maxScroll,
                    this.scroll - (int) Math.signum(amount) * PITCH));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    // ------------------------------------------------------------------ 画

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        context.fillGradient(0, 0, this.width, this.height, 0xC0101010, 0xC0101010);
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 10, 0xFFFFFF);
        // 当前挑的那张（没挑就是「不指定（按分类）」）。
        final Text now = this.current.isEmpty()
                ? tr("btn.pids_ad_image.clear") : labelOf(this.current);
        context.drawCenteredTextWithShadow(this.textRenderer,
                tr("gui.mtrlte.pids_xiamen.ad_override_row_selected", now),
                this.width / 2, 24, 0xFFAAAAAA);

        final int x = this.winX;
        final int y = this.winY;
        final int w = this.winW;
        final int h = this.winH;
        final int bottom = y + h;
        final int innerTop = y + LIST_PAD;
        final int innerBottom = bottom - LIST_PAD;

        context.fill(x, y, x + w, bottom, 0xFF141414);
        context.drawBorder(x, y, w, h, 0xFF555555);

        if (innerTop < innerBottom) {
            context.enableScissor(x + 1, innerTop, x + w - 1, innerBottom);
            final int textMax = w - (this.scrollable() ? 44 : 34);
            final boolean inWindow = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < bottom;
            for (int i = 0; i < this.rows.size(); i++) {
                final int rowTop = innerTop + i * PITCH - this.scroll;
                if (rowTop + ROW_H <= innerTop || rowTop >= innerBottom) {
                    continue;
                }
                final Row row = this.rows.get(i);
                final boolean checked = row.image().equals(this.current);
                final boolean hovered = inWindow && mouseY >= Math.max(rowTop, innerTop)
                        && mouseY < Math.min(rowTop + ROW_H, innerBottom);
                if (hovered) {
                    context.fill(x + 1, rowTop, x + w - (this.scrollable() ? 7 : 1), rowTop + ROW_H, 0x22FFFFFF);
                }
                final String label = this.textRenderer.trimToWidth(row.label().getString(), textMax);
                context.drawTextWithShadow(this.textRenderer, Text.literal(label), x + 4, rowTop + 6,
                        checked ? 0xFFFFFFFF : 0xFFAAAAAA);
                final int bx = x + w - (this.scrollable() ? 20 : 16);
                final int by = rowTop + 5;
                context.fill(bx, by, bx + 10, by + 10, 0xFF1A1A1A);
                context.drawBorder(bx, by, 10, 10, 0xFF9A9A9A);
                if (checked) {
                    context.fill(bx + 2, by + 2, bx + 8, by + 8, 0xFF38C24E);
                    context.drawBorder(bx + 2, by + 2, 6, 6, 0xFFD8FFDD);
                }
            }
            context.disableScissor();
        }

        if (this.scrollable()) {
            final int trackX = x + w - 7;
            final int trackTop = innerTop;
            final int trackH = Math.max(1, innerBottom - innerTop);
            context.fill(trackX, trackTop, trackX + 6, trackTop + trackH, 0x40FFFFFF);
            final int th = this.thumbH();
            final int ty = trackTop + (trackH - th) * this.scroll / Math.max(1, this.maxScroll);
            context.fill(trackX, ty, trackX + 6, ty + th, 0xFFBFBFBF);
        }
    }

    /** 当前那张的可读名字（列表里找；找不到就用 id 本身）。 */
    private Text labelOf(final String image) {
        for (final Row row : this.rows) {
            if (row.image().equals(image)) {
                return row.label();
            }
        }
        return Text.literal(image);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        back();
    }
}
