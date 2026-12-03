// 售票机通用配置面板：模式 / 颜色数据源 / 线路选择 / LED 文字。
package dev.js.mtrheadlight.machine;

import dev.js.mtrheadlight.compat.Buttons;

import dev.js.mtrheadlight.ColorPickerScreen;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.text.LiteralText;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * 售票机配置面板（所有款式共用）。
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

    private final List<ButtonWidget> modeButtons = new ArrayList<>();
    private final List<ButtonWidget> sourceButtons = new ArrayList<>();
    private ButtonWidget customButton;
    private ButtonWidget routeButton;
    private ButtonWidget scrollButton;

    public MachineConfigScreen(final BlockPos pos, final MachineConfig config,
                               final List<RouteChoice> routes) {
        super(new LiteralText("售票机设置"));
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
            final ButtonWidget button = Buttons.builder(new LiteralText(modeNames[i]), b -> {
                this.config = this.config.with(value, this.config.colorSource(), this.config.custom(),
                        this.config.line(), this.config.text(), this.config.scroll());
                refresh();
            }).dimensions(left + i * 80, y, 76, 20).build();
            button.active = this.config.supports(MachineConfig.CAP_MODE);
            this.modeButtons.add(button);
            this.addDrawableChild(button);
        }
        y += 28;

        if (this.config.supports(MachineConfig.CAP_COLOR)) {
            final String[] sourceNames = {"车站色", "线路色", "自选色"};
            this.sourceButtons.clear();
            for (int i = 0; i < 3; i++) {
                final int value = i;
                final ButtonWidget button = Buttons.builder(new LiteralText(sourceNames[i]), b -> {
                    this.config = this.config.with(this.config.mode(), value, this.config.custom(),
                            this.config.line(), this.config.text(), this.config.scroll());
                    refresh();
                }).dimensions(left + i * 80, y, 76, 20).build();
                this.sourceButtons.add(button);
                this.addDrawableChild(button);
            }
            y += 28;

            this.customButton = Buttons.builder(new LiteralText("自选颜色…"), b ->
                    this.client.setScreen(new ColorPickerScreen(this, "面板颜色", this.config.custom(), rgb -> {
                        this.config = this.config.with(this.config.mode(), this.config.colorSource(),
                                rgb & 0xFFFFFF, this.config.line(), this.config.text(), this.config.scroll());
                        this.client.setScreen(this);
                    }))).dimensions(left, y, 116, 20).build();
            this.addDrawableChild(this.customButton);

            // 线路：一个按钮，点进去是线路列表（不再铺一排色块）
            this.routeButton = Buttons.builder(routeLabel(), b ->
                    this.client.setScreen(new RouteSelectScreen(this, this.routes, color -> {
                        this.config = this.config.with(this.config.mode(), this.config.colorSource(),
                                this.config.custom(), color, this.config.text(), this.config.scroll());
                        this.client.setScreen(this);
                    }))).dimensions(left + 122, y, 118, 20).build();
            this.addDrawableChild(this.routeButton);
            y += 28;
        }

        if (this.config.supports(MachineConfig.CAP_LED)) {
            final TextFieldWidget field = new TextFieldWidget(this.textRenderer, left, y, 170, 20,
                    new LiteralText("LED 文字"));
            field.setMaxLength(64);
            field.setText(this.config.text());
            field.setChangedListener(s -> this.config = this.config.with(this.config.mode(),
                    this.config.colorSource(), this.config.custom(), this.config.line(), s,
                    this.config.scroll()));
            this.addDrawableChild(field);

            this.scrollButton = Buttons.builder(scrollLabel(), b -> {
                this.config = this.config.with(this.config.mode(), this.config.colorSource(),
                        this.config.custom(), this.config.line(), this.config.text(),
                        !this.config.scroll());
                b.setMessage(scrollLabel());
            }).dimensions(left + 178, y, 62, 20).build();
            this.addDrawableChild(this.scrollButton);
            y += 32;
        }

        this.addDrawableChild(Buttons.builder(new LiteralText("完成"), b -> {
            final MachineConfig finalConfig = this.config.normalized();
            final PacketByteBuf buf = PacketByteBufs.create();
            buf.writeBlockPos(this.pos);
            buf.writeVarInt(finalConfig.mode());
            buf.writeVarInt(finalConfig.colorSource());
            buf.writeInt(finalConfig.custom());
            buf.writeInt(finalConfig.line());
            buf.writeString(finalConfig.text(), 128);
            buf.writeBoolean(finalConfig.scroll());
            ClientPlayNetworking.send(MachineConfigNet.CHANNEL_SAVE, buf);
            this.close();
        }).dimensions(left, y, 116, 20).build());
        this.addDrawableChild(Buttons.builder(new LiteralText("取消"), b -> this.close())
                .dimensions(left + 124, y, 116, 20).build());

        refresh();
    }

    private Text scrollLabel() {
        return new LiteralText(this.config.scroll() ? "滚动" : "固定");
    }

    /** 「线路：1号线」这种标签；找不到名字就显示颜色值。 */
    private Text routeLabel() {
        for (final RouteChoice route : this.routes) {
            if ((route.color() & 0xFFFFFF) == (this.config.line() & 0xFFFFFF)) {
                return new LiteralText("线路：" + route.name());
            }
        }
        return new LiteralText(String.format("线路：#%06X", this.config.line()));
    }

    private void refresh() {
        final String[] modeNames = {"方速", "原版", "关机"};
        for (int i = 0; i < this.modeButtons.size(); i++) {
            this.modeButtons.get(i).setMessage(new LiteralText((this.config.mode() == i ? "▶ " : "") + modeNames[i]));
        }
        final String[] sourceNames = {"车站色", "线路色", "自选色"};
        for (int i = 0; i < this.sourceButtons.size(); i++) {
            this.sourceButtons.get(i).setMessage(new LiteralText(
                    (this.config.colorSource() == i ? "▶ " : "") + sourceNames[i]));
        }
        if (this.customButton != null) {
            this.customButton.active = this.config.colorSource() == 2;
            this.customButton.setMessage(new LiteralText(String.format("自选颜色：#%06X", this.config.custom())));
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
    public void render(final MatrixStack matrices, final int mouseX, final int mouseY, final float delta) {
        this.renderBackground(matrices);
        centeredShadow(matrices, this.title, this.width / 2,
                this.height / 2 - 104, 0xFFFFFF);
        super.render(matrices, mouseX, mouseY, delta);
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
