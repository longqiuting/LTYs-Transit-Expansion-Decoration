// 选择线路（配色）的界面：列出这个车站经过的线路，点一条就选它。
package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.compat.Buttons;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.text.LiteralText;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * 线路选择界面（参考 MTR 的线路列表：左边一条条线路，带颜色方块和名字）。
 *
 * <p>只列「这台售票机所在车站经过的线路」—— 由 {@link MachineConfigClient} 用
 * {@code ClientData.DATA_CACHE.stationIdToRoutes} 取出来。
 */
public final class RouteSelectScreen extends Screen {

    private static final int ROW = 22;
    private static final int VISIBLE = 9;

    private final Screen parent;
    private final List<RouteChoice> choices;
    private final IntConsumer onPick;
    private int page;

    public RouteSelectScreen(final Screen parent, final List<RouteChoice> choices,
                             final IntConsumer onPick) {
        super(new LiteralText("选择线路"));
        this.parent = parent;
        this.choices = choices;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        final int left = this.width / 2 - 110;
        final int top = this.height / 2 - 100;

        final int pages = Math.max(1, (this.choices.size() + VISIBLE - 1) / VISIBLE);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        final int from = this.page * VISIBLE;
        final int to = Math.min(this.choices.size(), from + VISIBLE);

        for (int i = from; i < to; i++) {
            final RouteChoice choice = this.choices.get(i);
            final String label = "■ " + choice.name();
            this.addDrawableChild(Buttons.builder(new LiteralText(label), b -> {
                this.onPick.accept(choice.color());
                this.close();
            }).dimensions(left, top + (i - from) * ROW, 220, 20).build());
        }

        if (pages > 1) {
            this.addDrawableChild(Buttons.builder(new LiteralText("◀"), b -> {
                this.page = (this.page + pages - 1) % pages;
                this.init(this.client, this.width, this.height);
            }).dimensions(left, top + VISIBLE * ROW + 6, 40, 20).build());
            this.addDrawableChild(Buttons.builder(new LiteralText(this.page + 1 + "/" + pages), b -> {
            }).dimensions(left + 44, top + VISIBLE * ROW + 6, 132, 20).build());
            this.addDrawableChild(Buttons.builder(new LiteralText("▶"), b -> {
                this.page = (this.page + 1) % pages;
                this.init(this.client, this.width, this.height);
            }).dimensions(left + 180, top + VISIBLE * ROW + 6, 40, 20).build());
        }

        this.addDrawableChild(Buttons.builder(new LiteralText("取消"), b -> this.close())
                .dimensions(left + 60, top + VISIBLE * ROW + 34, 100, 20).build());
    }

    @Override
    public void render(final MatrixStack matrices, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(matrices);
        centeredShadow(matrices, this.title, this.width / 2,
                this.height / 2 - 120, 0xFFFFFF);
        if (this.choices.isEmpty()) {
            centeredShadow(matrices, new LiteralText("这个车站没有线路数据"), this.width / 2, this.height / 2 - 60, 0xAAAAAA);
        }
        super.render(matrices, mouseX, mouseY, delta);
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

    /** 1.18.2 的 drawCenteredTextWithShadow 只收 OrderedText：这里按 Text 自己居中。 */
    private void centeredShadow(final MatrixStack matrices, final Text text, final int cx,
                                final int y, final int color) {
        drawTextWithShadow(matrices, this.textRenderer, text,
                cx - this.textRenderer.getWidth(text) / 2, y, color);
    }
}
