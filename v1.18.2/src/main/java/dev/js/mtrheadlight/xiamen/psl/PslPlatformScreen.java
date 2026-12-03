// 选站台的小列表（面板里「选择站台」点开）。
package dev.js.mtrheadlight.xiamen.psl;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;

import java.util.function.LongConsumer;

/** 站台列表：一行一个，点了就绑定。 */
public final class PslPlatformScreen extends Screen {

    private static final int ROW = 20;
    private static final int VISIBLE = 10;

    private final Screen parent;
    private final long[] ids;
    private final String[] names;
    private final LongConsumer onPick;
    private int page;

    public PslPlatformScreen(final Screen parent, final long[] ids, final String[] names,
                             final LongConsumer onPick) {
        super(new net.minecraft.text.LiteralText("选择站台"));
        this.parent = parent;
        this.ids = ids;
        this.names = names;
        this.onPick = onPick;
    }

    /** 1.18.2 没有 {@code clearAndInit()}：先清子控件再跑一次 {@link #init()}。 */
    private void rebuild() {
        this.clearChildren();
        this.init();
    }

    @Override
    protected void init() {
        final int left = this.width / 2 - 120;
        final int top = this.height / 2 - 100;
        final int pages = Math.max(1, (this.ids.length + VISIBLE - 1) / VISIBLE);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        final int from = this.page * VISIBLE;
        final int to = Math.min(this.ids.length, from + VISIBLE);

        for (int i = from; i < to; i++) {
            final int index = i;
            final String label = this.names[i] == null || this.names[i].isEmpty()
                    ? "站台 #" + this.ids[i] : this.names[i];
            this.addDrawableChild(dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText(label), b -> {
                this.onPick.accept(this.ids[index]);
                this.close();
            }).dimensions(left, top + (i - from) * ROW, 240, 18).build());
        }

        if (pages > 1) {
            this.addDrawableChild(dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText("◀"), b -> {
                this.page = (this.page + pages - 1) % pages;
                this.rebuild();
            }).dimensions(left, top + VISIBLE * ROW + 6, 40, 20).build());
            this.addDrawableChild(dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText(this.page + 1 + "/" + pages), b -> {
            }).dimensions(left + 44, top + VISIBLE * ROW + 6, 152, 20).build());
            this.addDrawableChild(dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText("▶"), b -> {
                this.page = (this.page + 1) % pages;
                this.rebuild();
            }).dimensions(left + 200, top + VISIBLE * ROW + 6, 40, 20).build());
        }

        this.addDrawableChild(dev.js.mtrheadlight.compat.Buttons.builder(new net.minecraft.text.LiteralText("取消"), b -> this.close())
                .dimensions(left + 70, top + VISIBLE * ROW + 34, 100, 20).build());
    }

    @Override
    public void render(final MatrixStack matrices, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(matrices);
        centered(matrices, this.title, this.height / 2 - 120, 0xFFFFFF);
        if (this.ids.length == 0) {
            centered(matrices, new net.minecraft.text.LiteralText("这个世界没有站台数据"), this.height / 2 - 60, 0xAAAAAA);
        }
        super.render(matrices, mouseX, mouseY, delta);
    }

    /** 1.19.4 的 TextRenderer 还没有 {@code drawCenteredTextWithShadow}（1.20 才加），手动对中。 */
    private void centered(final MatrixStack matrices, final Text text, final int y, final int color) {
        this.textRenderer.drawWithShadow(matrices, text,
                (this.width - this.textRenderer.getWidth(text)) / 2.0F, y, color);
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
