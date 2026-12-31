// 绳索图标选择屏：浏览所有已加载的资源包图片（全部 namespace 的 png/jpg/jpeg/gif），
// 学方速 ResourceSelectionScreen：搜索栏 + 命名空间 / 目录层级导航 + 屏内缩略图预览，
// 点选后回调 Identifier（null = 清空图标）。
package dev.js.mtrheadlight.railing;
import dev.js.mtrheadlight.ui.LtedField;
import dev.js.mtrheadlight.ui.LtedButton;

import dev.js.mtrheadlight.ui.LtedUi;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * 图标选择子屏（单个选取，选完立刻返回面板）：
 * <ul>
 *   <li><b>浏览</b>：{@link RopeIconCache#listAllImages()} 列出的所有已加载 png/jpg/jpeg/gif，
 *       第一层是命名空间，点进去按目录层级浏览（和方速 ResourceSelectionScreen 一致）；</li>
 *   <li><b>搜索</b>：搜索框输入关键词（空格分词，全部要命中）→ 全局跨命名空间搜图片 id；</li>
 *   <li><b>预览</b>：左侧列表，右侧预览栏直接用 {@link RopeIconCache#frameOf} 的贴图在屏内画缩略图；</li>
 *   <li><b>选择</b>：单击图片选中并预览，再点一次同一张（或按 Esc）回调；
 *       点路径栏 / 「上一级」返回上级目录；「清空」回调 null；「取消」不改。</li>
 * </ul>
 */
public final class RopeIconPickScreen extends Screen {

    private static final int ROW_H = 16;
    private static final int PREVIEW_W = 126;

    private final Screen parent;
    private final Consumer<Identifier> onPick;
    private List<Identifier> allImages = List.of();

    /** null = 命名空间层级；否则 = 当前命名空间。 */
    private String namespace;
    private String currentPath = "";
    private String query = "";
    private List<Entry> entries = List.of();
    private Identifier selected;
    private boolean pickedImage;
    private int scrollOffset;
    private boolean updatingSearch;
    private boolean draggingScrollBar;
    private int scrollGrab = -1;

    private TextFieldWidget searchField;

    // 布局（init 里算）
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

    public RopeIconPickScreen(final Screen parent, final Consumer<Identifier> onPick) {
        this(parent,onPick,Text.literal("选择图标"),null);
    }

    public RopeIconPickScreen(Screen parent, Consumer<Identifier> onPick, Text title, Identifier current) {
        super(title);
        this.selected = current;
        this.parent = parent;
        this.onPick = onPick;
    }

    // ------------------------------------------------------------------ 初始化

    @Override
    protected void init() {
        this.allImages = RopeIconCache.listAllImages();
        this.pw = Math.max(260, Math.min(380, this.width - 20));
        this.ph = Math.max(190, Math.min(290, this.height - 20));
        this.left = this.width / 2 - this.pw / 2;
        this.top = this.height / 2 - this.ph / 2;

        this.listX = this.left + 8;
        this.listY = this.top + 58;
        this.listH = Math.max(40, this.top + this.ph - 34 - this.listY);
        this.previewW = PREVIEW_W;
        this.previewX = this.left + this.pw - 8 - this.previewW;
        this.listW = Math.max(80, this.previewX - 6 - this.listX);
        this.previewY = this.listY;
        this.previewH = this.listH;

        this.searchField = new LtedField(this.textRenderer, this.left + 8, this.top + 36,
                this.pw - 16, 18, Text.literal("搜索图片"));
        this.searchField.setMaxLength(128);
        this.searchField.setPlaceholder(Text.literal("搜索：图片名 / 命名空间:路径（空格分词）"));
        this.searchField.setText(this.query);
        this.searchField.setChangedListener(this::onSearchChanged);
        this.addDrawableChild(this.searchField);

        final int btnY = this.top + this.ph - 28;
        this.addDrawableChild(LtedButton.of(Text.literal("上一级"), b -> {
            this.navigateUp();
        }).dimensions(this.left + 8, btnY, 50, 20).build());

        this.addDrawableChild(LtedButton.of(Text.literal("清空"), b -> {
            if (this.onPick != null) {
                this.onPick.accept(null);
            }
        }).dimensions(this.left + 62, btnY, 46, 20).build());


        this.addDrawableChild(LtedButton.of(Text.literal("取消"), b -> this.cancel())
                .dimensions(this.left + this.pw - 66, btnY, 58, 20).build());

        this.rebuildEntries();
    }

    // ------------------------------------------------------------------ 目录 / 搜索逻辑

    private void onSearchChanged(final String value) {
        if (this.updatingSearch) {
            return;
        }
        this.query = value == null ? "" : value;
        this.scrollOffset = 0;
        this.rebuildEntries();
    }

    private boolean isSearching() {
        return !this.query.trim().isEmpty();
    }

    private void clearSearch() {
        this.query = "";
        this.scrollOffset = 0;
        if (this.searchField != null && !this.searchField.getText().isEmpty()) {
            this.updatingSearch = true;
            this.searchField.setText("");
            this.updatingSearch = false;
        }
    }

    private void rebuildEntries() {
        final List<Entry> out = new ArrayList<>();
        final String q = this.query.trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty()) {
            // 全局搜索：跨命名空间匹配 "ns:path"。
            final String[] words = q.split("\\s+");
            for (final Identifier id : this.allImages) {
                final String searchable = (id.getNamespace()+":"+RopeIconCache.displayPath(id)+" "+id.getPath()).toLowerCase(Locale.ROOT);
                boolean matches = true;
                for (final String word : words) {
                    if (!searchable.contains(word)) {
                        matches = false;
                        break;
                    }
                }
                if (matches) {
                    out.add(new Entry(id.getNamespace()+":"+RopeIconCache.displayPath(id), false, id, id.getNamespace(), id.getPath()));
                }
            }
        } else if (this.namespace == null) {
            // 第一层：命名空间列表。
            final TreeSet<String> namespaces = new TreeSet<>();
            for (final Identifier id : this.allImages) {
                namespaces.add(id.getNamespace());
            }
            for (final String ns : namespaces) {
                out.add(new Entry(ns, true, null, ns, ""));
            }
        } else {
            // 当前命名空间下的子目录 + 当前目录里的图片。
            final TreeSet<String> dirs = new TreeSet<>();
            final TreeSet<String> files = new TreeSet<>();
            final Map<String, Identifier> byName = new HashMap<>();
            final String prefix = this.currentPath.isEmpty() ? "" : this.currentPath + "/";
            for (final Identifier id : this.allImages) {
                if (!id.getNamespace().equals(this.namespace)) {
                    continue;
                }
                final String path = RopeIconCache.displayPath(id);
                if (!path.startsWith(prefix)) {
                    continue;
                }
                final String relative = path.substring(prefix.length());
                if (relative.isEmpty()) {
                    continue;
                }
                final int slash = relative.indexOf('/');
                if (slash >= 0) {
                    dirs.add(relative.substring(0, slash));
                } else {
                    files.add(relative);
                    byName.put(relative, id);
                }
            }
            for (final String d : dirs) {
                final String full = this.currentPath.isEmpty() ? d : this.currentPath + "/" + d;
                out.add(new Entry(d, true, null, this.namespace, full));
            }
            for (final String f : files) {
                final String full = this.currentPath.isEmpty() ? f : this.currentPath + "/" + f;
                out.add(new Entry(f, false, byName.get(f), this.namespace, full));
            }
        }
        this.entries = out;
        this.clampScroll();
    }

    private void navigateUp() {
        if (this.isSearching()) {
            this.clearSearch();
            this.rebuildEntries();
            return;
        }
        if (this.namespace == null) {
            return;
        }
        if (this.currentPath.isEmpty()) {
            this.namespace = null;
        } else {
            final int slash = this.currentPath.lastIndexOf('/');
            this.currentPath = slash >= 0 ? this.currentPath.substring(0, slash) : "";
        }
        this.selected = null;
        this.scrollOffset = 0;
        this.rebuildEntries();
    }

    private void handleEntryClick(final Entry entry) {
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
            return;
        }
        if (entry.id == null) {
            return;
        }
        if (entry.id.equals(this.selected)) {
            // 再点一次同一张：直接应用。
            this.pick(entry.id);
            return;
        }
        this.selected = entry.id;
        this.pickedImage = true;
    }

    private void pick(final Identifier id) {
        if (this.onPick != null) {
            this.onPick.accept(id);
        }
    }

    private void cancel() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    @Override
    public void close() {
        if (this.pickedImage && this.selected != null) this.pick(this.selected); else this.cancel();
    }

    // ------------------------------------------------------------------ 滚动 / 点击

    private int maxScroll() {
        return Math.max(0, this.entries.size() * ROW_H - Math.max(1, this.listH - 2));
    }

    private void clampScroll() {
        this.scrollOffset = Math.max(0, Math.min(this.maxScroll(), this.scrollOffset));
    }

    private boolean hitScrollBar(final double mx, final double my) {
        return this.maxScroll() > 0 && mx >= this.listX + this.listW - 8
                && mx < this.listX + this.listW + 2
                && my >= this.listY + 1 && my < this.listY + this.listH - 1;
    }

    private int scrollThumbH() {
        final int trackH = this.listH - 2;
        return Math.max(14, (int) ((long) trackH * trackH / (long) Math.max(1, this.entries.size() * ROW_H)));
    }

    private void applyScrollFromMouse(final double my, final int grab) {
        final int trackH = this.listH - 2;
        final int thumb = this.scrollThumbH();
        final int track = Math.max(1, trackH - thumb);
        final double py = grab < 0 ? my - (this.listY + 1) - thumb / 2.0 : my - grab - (this.listY + 1);
        this.scrollOffset = (int) Math.round(Math.max(0, Math.min(track, py)) * this.maxScroll() / (double) track);
        this.clampScroll();
    }

    private boolean inList(final double mx, final double my) {
        return mx >= this.listX && mx < this.listX + this.listW
                && my >= this.listY + 1 && my < this.listY + this.listH - 1;
    }

    @Override
    public boolean mouseClicked(final double mouseX, final double mouseY, final int button) {
        if (button == 0 && this.hitScrollBar(mouseX, mouseY)) {
            final int trackH = this.listH - 2;
            final int thumb = this.scrollThumbH();
            final int thumbY = this.listY + 1 + (int) ((long) (trackH - thumb) * this.scrollOffset / Math.max(1, this.maxScroll()));
            this.scrollGrab = (mouseY >= thumbY && mouseY < thumbY + thumb) ? (int) (mouseY - thumbY) : -1;
            this.draggingScrollBar = true;
            this.applyScrollFromMouse(mouseY, this.scrollGrab);
            return true;
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button != 0) {
            return false;
        }
        if (this.searchField != null) {
            this.searchField.setFocused(false);
        }
        // 路径栏：点一下返回上级。
        if (mouseX >= this.left + 8 && mouseX < this.left + this.pw - 8
                && mouseY >= this.top + 16 && mouseY < this.top + 32) {
            this.navigateUp();
            return true;
        }
        if (this.inList(mouseX, mouseY)) {
            final int index = (int) ((mouseY - (this.listY + 1) + this.scrollOffset) / ROW_H);
            if (index >= 0 && index < this.entries.size()) {
                this.handleEntryClick(this.entries.get(index));
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(final double mouseX, final double mouseY, final int button, final double deltaX, final double deltaY) {
        if (this.draggingScrollBar) {
            this.applyScrollFromMouse(mouseY, this.scrollGrab);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean mouseReleased(final double mouseX, final double mouseY, final int button) {
        if (this.draggingScrollBar) {
            this.draggingScrollBar = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(final double mouseX, final double mouseY, final double amount) {
        if (this.inList(mouseX, mouseY)) {
            this.scrollOffset -= (int) Math.round(amount * ROW_H);
            this.clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    // ------------------------------------------------------------------ 绘制

    private String pathText() {
        if (this.isSearching()) {
            return "搜索：" + this.query.trim() + "（全命名空间）";
        }
        if (this.namespace == null) {
            return "/ 全部命名空间";
        }
        return this.namespace + ":" + (this.currentPath.isEmpty() ? "" : "/" + this.currentPath);
    }

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context, this.width, this.height);
        LtedUi.panel(context, this.left, this.top, this.pw, this.ph);

        // 标题 + 总数
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, this.top + 6,
                0xFFFFFFFF);
        final String countText = "共 " + this.allImages.size() + " 张";
        context.drawText(this.textRenderer, countText,
                this.left + this.pw - 8 - this.textRenderer.getWidth(countText), this.top + 6,
                LtedUi.ARGB_LIGHT_GRAY, false);

        // 路径栏（点击返回上级）
        context.fill(this.left + 8, this.top + 16, this.left + this.pw - 8, this.top + 32, LtedUi.CONTROL);
        context.drawBorder(this.left + 8, this.top + 16, this.pw - 16, 16, LtedUi.ARGB_GRAY);
        context.drawText(this.textRenderer,
                this.textRenderer.trimToWidth(this.pathText(), this.pw - 22),
                this.left + 11, this.top + 20, LtedUi.FOCUS, false);

        // 列表
        context.fill(this.listX, this.listY, this.listX + this.listW, this.listY + this.listH, LtedUi.FIELD);
        context.drawBorder(this.listX, this.listY, this.listW, this.listH, LtedUi.ARGB_GRAY);
        this.clampScroll();
        context.enableScissor(this.listX + 1, this.listY + 1, this.listX + this.listW - 1,
                this.listY + this.listH - 1);
        final boolean overList = this.inList(mouseX, mouseY);
        final int hoverIndex = overList
                ? (int) ((mouseY - (this.listY + 1) + this.scrollOffset) / ROW_H) : -1;
        final int first = this.scrollOffset / ROW_H;
        final int visible = this.listH / ROW_H + 2;
        for (int i = first; i < Math.min(this.entries.size(), first + visible); i++) {
            final Entry entry = this.entries.get(i);
            final int rowY = this.listY + 1 + (i - first) * ROW_H - (this.scrollOffset - first * ROW_H);
            final int rowBottom = rowY + ROW_H;
            if (rowBottom <= this.listY + 1 || rowY >= this.listY + this.listH - 1) {
                continue;
            }
            final boolean isSelected = !entry.dir && entry.id != null && entry.id.equals(this.selected);
            if (isSelected) {
                context.fill(this.listX + 1, rowY, this.listX + this.listW - 1, rowBottom, LtedUi.CONTROL);
            } else if (i == hoverIndex) {
                context.fill(this.listX + 1, rowY, this.listX + this.listW - 1, rowBottom, LtedUi.ARGB_GRAY);
            } else if ((i & 1) == 1) {
                context.fill(this.listX + 1, rowY, this.listX + this.listW - 1, rowBottom, 0x10FFFFFF);
            }
            final String label = entry.dir ? "[" + entry.name + "]" : entry.name;
            final int color = entry.dir ? LtedUi.FOCUS : (isSelected ? 0xFFFFFFFF : LtedUi.ARGB_LIGHT_GRAY);
            context.drawText(this.textRenderer,
                    this.textRenderer.trimToWidth(label, this.listW - 10),
                    this.listX + 5, rowY + (ROW_H - 8) / 2, color, false);
        }
        if (this.entries.isEmpty()) {
            final String msg = this.isSearching() ? "没有匹配的图片"
                    : (this.namespace == null ? "没有已加载的图片" : "当前目录没有图片");
            context.drawCenteredTextWithShadow(this.textRenderer, msg,
                    this.listX + this.listW / 2, this.listY + Math.max(8, this.listH / 2 - 4), LtedUi.ARGB_LIGHT_GRAY);
        }
        context.disableScissor();

        // 滚动条
        final int maxScroll = this.maxScroll();
        if (maxScroll > 0) {
            final int trackH = this.listH - 2;
            final int thumbH = this.scrollThumbH();
            final int thumbY = this.listY + 1
                    + (int) ((long) (trackH - thumbH) * this.scrollOffset / maxScroll);
            context.fill(this.listX + this.listW - 5, this.listY + 1, this.listX + this.listW - 1,
                    this.listY + this.listH - 1, LtedUi.FIELD);
            context.fill(this.listX + this.listW - 5, thumbY, this.listX + this.listW - 1,
                    thumbY + thumbH, LtedUi.ARGB_GRAY);
        }

        // 预览栏（屏内画缩略图）
        context.fill(this.previewX, this.previewY, this.previewX + this.previewW,
                this.previewY + this.previewH, LtedUi.FIELD);
        context.drawBorder(this.previewX, this.previewY, this.previewW, this.previewH, LtedUi.ARGB_GRAY);
        if (this.selected == null) {
            context.drawCenteredTextWithShadow(this.textRenderer, "单击图片",
                    this.previewX + this.previewW / 2, this.previewY + this.previewH / 2 - 14, LtedUi.ARGB_LIGHT_GRAY);
            context.drawCenteredTextWithShadow(this.textRenderer, "Esc 应用",
                    this.previewX + this.previewW / 2, this.previewY + this.previewH / 2 - 2, LtedUi.ARGB_LIGHT_GRAY);
        } else {
            final String source = this.selected.toString();
            final Identifier frame = RopeIconCache.frameOf(source, System.currentTimeMillis());
            double aspect = RopeIconCache.pixelAspect(source);
            if (!(aspect > 0.0D) || !Double.isFinite(aspect)) {
                aspect = 1.0D;
            }
            final int boxW = Math.max(1, this.previewW - 12);
            final int boxH = Math.max(1, this.previewH - 38);
            int drawW;
            int drawH;
            if ((double) boxW / (double) boxH > aspect) {
                drawH = boxH;
                drawW = Math.max(1, (int) Math.round(boxH * aspect));
            } else {
                drawW = boxW;
                drawH = Math.max(1, (int) Math.round(boxW / aspect));
            }
            final int px = this.previewX + (this.previewW - drawW) / 2;
            final int py = this.previewY + 6 + (boxH - drawH) / 2;
            if (frame != null) {
                context.fill(px - 1, py - 1, px + drawW + 1, py + drawH + 1, LtedUi.ARGB_GRAY);
                // 9 参重载：源区域 = 输出尺寸 = drawW×drawH，UV 按 drawW/drawH 归一 → 整张图缩放到框里。
                context.drawTexture(frame, px, py, 0.0F, 0.0F, drawW, drawH, drawW, drawH);
            } else {
                context.drawCenteredTextWithShadow(this.textRenderer, "无法预览",
                        this.previewX + this.previewW / 2, py + drawH / 2 - 4, 0xFFFFAA55);
            }
            final String name = this.textRenderer.trimToWidth(source, this.previewW - 10);
            context.drawText(this.textRenderer, name, this.previewX + 5,
                    this.previewY + this.previewH - 24, LtedUi.ARGB_LIGHT_GRAY, false);
            context.drawText(this.textRenderer, "再点一次 / Esc 应用", this.previewX + 5,
                    this.previewY + this.previewH - 13, 0xFF88CC88, false);
        }

        super.render(context, mouseX, mouseY, delta);
    }

    /** 列表的一项：目录（命名空间 / 子目录）或图片文件。 */
    private static final class Entry {
        final String name;
        final boolean dir;
        final Identifier id;
        final String namespace;
        final String path;

        Entry(final String name, final boolean dir, final Identifier id,
              final String namespace, final String path) {
            this.name = name;
            this.dir = dir;
            this.id = id;
            this.namespace = namespace;
            this.path = path;
        }
    }
}
