// 选站台的小列表（面板里「选择站台」点开）。
package dev.js.mtrheadlight.xiamen.psl;

import java.util.function.LongConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 站台列表：一行一个，点了就绑定。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code PslPlatformScreen.java} 一一对应）：
 * {@code addDrawableChild} → {@link #addRenderableWidget}，
 * {@code clearAndInit()} → {@link #rebuildWidgets}，{@code close()} → {@link #onClose}，
 * {@code shouldPause()} → {@link #isPauseScreen}。
 */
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
        super(Component.literal("选择站台"));
        this.parent = parent;
        this.ids = ids;
        this.names = names;
        this.onPick = onPick;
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
            this.addRenderableWidget(Button.builder(Component.literal(label), b -> {
                this.onPick.accept(this.ids[index]);
                this.onClose();
            }).bounds(left, top + (i - from) * ROW, 240, 18).build());
        }

        if (pages > 1) {
            this.addRenderableWidget(Button.builder(Component.literal("◀"), b -> {
                this.page = (this.page + pages - 1) % pages;
                this.rebuildWidgets();
            }).bounds(left, top + VISIBLE * ROW + 6, 40, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal(this.page + 1 + "/" + pages), b -> {
            }).bounds(left + 44, top + VISIBLE * ROW + 6, 152, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("▶"), b -> {
                this.page = (this.page + 1) % pages;
                this.rebuildWidgets();
            }).bounds(left + 200, top + VISIBLE * ROW + 6, 40, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("取消"), b -> this.onClose())
                .bounds(left + 70, top + VISIBLE * ROW + 34, 100, 20).build());
    }

    @Override
    public void render(final GuiGraphics context, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(context);
        context.drawCenteredString(this.font, this.title, this.width / 2,
                this.height / 2 - 120, 0xFFFFFF);
        if (this.ids.length == 0) {
            context.drawCenteredString(this.font,
                    Component.literal("这个世界没有站台数据"), this.width / 2, this.height / 2 - 60, 0xAAAAAA);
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
