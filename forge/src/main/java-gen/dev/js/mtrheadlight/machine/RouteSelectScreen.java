// 选择线路（配色）的界面：列出这个车站经过的线路，点一条就选它。
package dev.js.mtrheadlight.machine;

import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 线路选择界面（参考 MTR 的线路列表：左边一条条线路，带颜色方块和名字）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code machine/RouteSelectScreen.java} 一一对应）：
 * {@code DrawContext} → {@link GuiGraphics}，{@code ButtonWidget} → {@link Button}，
 * {@code clearAndInit()} → {@code rebuildWidgets()}，{@code close()} → {@code onClose()}。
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
        super(Component.literal("选择线路"));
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
            this.addRenderableWidget(Button.builder(Component.literal(label), b -> {
                this.onPick.accept(choice.color());
                this.onClose();
            }).bounds(left, top + (i - from) * ROW, 220, 20).build());
        }

        if (pages > 1) {
            this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> {
                this.page = (this.page + pages - 1) % pages;
                this.rebuildWidgets();
            }).bounds(left, top + VISIBLE * ROW + 6, 40, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal(this.page + 1 + "/" + pages), b -> {
            }).bounds(left + 44, top + VISIBLE * ROW + 6, 132, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> {
                this.page = (this.page + 1) % pages;
                this.rebuildWidgets();
            }).bounds(left + 180, top + VISIBLE * ROW + 6, 40, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("取消"), b -> this.onClose())
                .bounds(left + 60, top + VISIBLE * ROW + 34, 100, 20).build());
    }

    @Override
    public void render(final GuiGraphics context, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(context);
        context.drawCenteredString(this.font, this.title, this.width / 2,
                this.height / 2 - 120, 0xFFFFFF);
        if (this.choices.isEmpty()) {
            context.drawCenteredString(this.font,
                    Component.literal("这个车站没有线路数据"), this.width / 2, this.height / 2 - 60, 0xAAAAAA);
        }
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
