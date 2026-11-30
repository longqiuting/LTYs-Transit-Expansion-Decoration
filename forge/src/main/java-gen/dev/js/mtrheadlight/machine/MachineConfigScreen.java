// 售票机通用配置面板：模式 / 颜色数据源 / 线路选择 / LED 文字。
package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.forge.platform.Net;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;

/**
 * 售票机配置面板（所有款式共用）。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code machine/MachineConfigScreen.java} 一一对应）：
 * {@code Screen}/{@code ButtonWidget}/{@code TextFieldWidget}/{@code DrawContext}
 * → {@code Screen}/{@code Button}/{@code EditBox}/{@code GuiGraphics}；
 * {@code ClientPlayNetworking.send} → {@link Net#sendToServer}，{@code close()} → {@code onClose()}。
 *
 * <p>三行：<b>售票机模式</b>、<b>面板颜色数据源</b>（车站色 / 线路色 / 自选色）、<b>LED 文字</b>。
 * 选「线路色」后下面出现一个「线路：xxx」按钮，点进去是线路列表（和 MTR 的线路选择一个样子），
 * 而不是把颜色方块直接铺在面板上。
 */
public final class MachineConfigScreen extends Screen {

    private static final int W = 240;

    private final BlockPos pos;
    private final List<RouteChoice> routes;
    private MachineConfig config;

    private final List<Button> modeButtons = new ArrayList<>();
    private final List<Button> sourceButtons = new ArrayList<>();
    private Button customButton;
    private Button routeButton;
    private Button scrollButton;

    public MachineConfigScreen(final BlockPos pos, final MachineConfig config,
                               final List<RouteChoice> routes) {
        super(Component.literal("售票机设置"));
        this.pos = pos;
        this.config = config;
        this.routes = routes;
    }

    @Override
    protected void init() {
        final int left = this.width / 2 - W / 2;
        int y = this.height / 2 - 84;

        final String[] modeNames = {"方速", "原版", "关机"};
        this.modeButtons.clear();
        for (int i = 0; i < 3; i++) {
            final int value = i;
            final Button button = Button.builder(Component.literal(modeNames[i]), b -> {
                this.config = this.config.with(value, this.config.colorSource(), this.config.custom(),
                        this.config.line(), this.config.text(), this.config.scroll());
                refresh();
            }).bounds(left + i * 80, y, 76, 20).build();
            button.active = this.config.supports(MachineConfig.CAP_MODE);
            this.modeButtons.add(button);
            this.addRenderableWidget(button);
        }
        y += 28;

        if (this.config.supports(MachineConfig.CAP_COLOR)) {
            final String[] sourceNames = {"车站色", "线路色", "自选色"};
            this.sourceButtons.clear();
            for (int i = 0; i < 3; i++) {
                final int value = i;
                final Button button = Button.builder(Component.literal(sourceNames[i]), b -> {
                    this.config = this.config.with(this.config.mode(), value, this.config.custom(),
                            this.config.line(), this.config.text(), this.config.scroll());
                    refresh();
                }).bounds(left + i * 80, y, 76, 20).build();
                this.sourceButtons.add(button);
                this.addRenderableWidget(button);
            }
            y += 28;

            this.customButton = Button.builder(Component.literal("自选颜色…"), b ->
                    this.minecraft.setScreen(new ColorPickerScreen(this, "面板颜色", this.config.custom(), rgb -> {
                        this.config = this.config.with(this.config.mode(), this.config.colorSource(),
                                rgb & 0xFFFFFF, this.config.line(), this.config.text(), this.config.scroll());
                        this.minecraft.setScreen(this);
                    }))).bounds(left, y, 116, 20).build();
            this.addRenderableWidget(this.customButton);

            // 线路：一个按钮，点进去是线路列表（不再铺一排色块）
            this.routeButton = Button.builder(routeLabel(), b ->
                    this.minecraft.setScreen(new RouteSelectScreen(this, this.routes, color -> {
                        this.config = this.config.with(this.config.mode(), this.config.colorSource(),
                                this.config.custom(), color, this.config.text(), this.config.scroll());
                        this.minecraft.setScreen(this);
                    }))).bounds(left + 122, y, 118, 20).build();
            this.addRenderableWidget(this.routeButton);
            y += 28;
        }

        if (this.config.supports(MachineConfig.CAP_LED)) {
            final EditBox field = new EditBox(this.font, left, y, 170, 20,
                    Component.literal("LED 文字"));
            field.setMaxLength(64);
            field.setValue(this.config.text());
            field.setResponder(s -> this.config = this.config.with(this.config.mode(),
                    this.config.colorSource(), this.config.custom(), this.config.line(), s,
                    this.config.scroll()));
            this.addRenderableWidget(field);

            this.scrollButton = Button.builder(scrollLabel(), b -> {
                this.config = this.config.with(this.config.mode(), this.config.colorSource(),
                        this.config.custom(), this.config.line(), this.config.text(),
                        !this.config.scroll());
                b.setMessage(scrollLabel());
            }).bounds(left + 178, y, 62, 20).build();
            this.addRenderableWidget(this.scrollButton);
            y += 32;
        }

        this.addRenderableWidget(Button.builder(Component.literal("完成"), b -> {
            final MachineConfig finalConfig = this.config.normalized();
            final FriendlyByteBuf buf = Net.buf();
            buf.writeBlockPos(this.pos);
            buf.writeVarInt(finalConfig.mode());
            buf.writeVarInt(finalConfig.colorSource());
            buf.writeInt(finalConfig.custom());
            buf.writeInt(finalConfig.line());
            buf.writeUtf(finalConfig.text(), 128);
            buf.writeBoolean(finalConfig.scroll());
            Net.sendToServer(MachineConfigNet.CHANNEL_SAVE, buf);
            this.onClose();
        }).bounds(left, y, 116, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("取消"), b -> this.onClose())
                .bounds(left + 124, y, 116, 20).build());

        refresh();
    }

    private Component scrollLabel() {
        return Component.literal(this.config.scroll() ? "滚动" : "固定");
    }

    /** 「线路：1号线」这种标签；找不到名字就显示颜色值。 */
    private Component routeLabel() {
        for (final RouteChoice route : this.routes) {
            if ((route.color() & 0xFFFFFF) == (this.config.line() & 0xFFFFFF)) {
                return Component.literal("线路：" + route.name());
            }
        }
        return Component.literal(String.format("线路：#%06X", this.config.line()));
    }

    private void refresh() {
        final String[] modeNames = {"方速", "原版", "关机"};
        for (int i = 0; i < this.modeButtons.size(); i++) {
            this.modeButtons.get(i).setMessage(Component.literal((this.config.mode() == i ? "▶ " : "") + modeNames[i]));
        }
        final String[] sourceNames = {"车站色", "线路色", "自选色"};
        for (int i = 0; i < this.sourceButtons.size(); i++) {
            this.sourceButtons.get(i).setMessage(Component.literal(
                    (this.config.colorSource() == i ? "▶ " : "") + sourceNames[i]));
        }
        if (this.customButton != null) {
            this.customButton.active = this.config.colorSource() == 2;
            this.customButton.setMessage(Component.literal(String.format("自选颜色：#%06X", this.config.custom())));
        }
        if (this.routeButton != null) {
            this.routeButton.active = this.config.colorSource() == 1;
            this.routeButton.setMessage(routeLabel());
        }
        if (this.scrollButton != null) {
            this.scrollButton.setMessage(scrollLabel());
        }
    }

    @Override
    public void render(final GuiGraphics context, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(context);
        context.drawCenteredString(this.font, this.title, this.width / 2,
                this.height / 2 - 104, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
