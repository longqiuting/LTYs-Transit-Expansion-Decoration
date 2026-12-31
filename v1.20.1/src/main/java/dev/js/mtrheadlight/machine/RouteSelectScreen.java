// 选择线路（配色）的界面：列出这个车站经过的线路，点一条就选它。
package dev.js.mtrheadlight.machine;
import dev.js.mtrheadlight.ui.LtedButton;

import dev.js.mtrheadlight.ui.LtedUi;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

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
    private int page, top, visible;

    public RouteSelectScreen(final Screen parent, final List<RouteChoice> choices,
                             final IntConsumer onPick) {
        super(Text.literal("选择线路"));
        this.parent = parent;
        this.choices = choices;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        final int left = this.width / 2 - 110;
        visible = Math.max(1, Math.min(VISIBLE, (height - 92) / ROW));
        top = (height - visible * ROW - 38) / 2;

        final int pages = Math.max(1, (this.choices.size() + visible - 1) / visible);
        this.page = Math.max(0, Math.min(this.page, pages - 1));
        final int from = this.page * visible;
        final int to = Math.min(this.choices.size(), from + visible);

        for (int i = from; i < to; i++) {
            final RouteChoice choice = this.choices.get(i);
            final String label = "■ " + choice.name();
            this.addDrawableChild(LtedButton.of(Text.literal(label), b -> {
                this.onPick.accept(choice.color());
                this.close();
            }).dimensions(left, top + (i - from) * ROW, 220, 20).build());
        }

        if (pages > 1) {
            this.addDrawableChild(LtedButton.of(Text.literal("◀"), b -> {
                this.page = (this.page + pages - 1) % pages;
                this.clearAndInit();
            }).dimensions(left, top + visible * ROW + 6, 40, 20).build());
            this.addDrawableChild(LtedButton.of(Text.literal(this.page + 1 + "/" + pages), b -> {
            }).dimensions(left + 44, top + visible * ROW + 6, 132, 20).build());
            this.addDrawableChild(LtedButton.of(Text.literal("▶"), b -> {
                this.page = (this.page + 1) % pages;
                this.clearAndInit();
            }).dimensions(left + 180, top + visible * ROW + 6, 40, 20).build());
        }

        this.addDrawableChild(LtedButton.of(Text.literal("取消"), b -> this.close())
                .dimensions(left + 60, top + visible * ROW + 34, 100, 20).build());
    }

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context, this.width, this.height);
        LtedUi.panel(context, width / 2 - 120, top - 22, 240, visible * ROW + 84);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2,
                top - 15, 0xFFFFFF);
        if (this.choices.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("暂无车站线路数据"), this.width / 2, this.height / 2 - 60, LtedUi.ARGB_LIGHT_GRAY);
        }
        super.render(context, mouseX, mouseY, delta);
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
