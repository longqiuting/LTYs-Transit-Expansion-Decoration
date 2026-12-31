// 售票机通用配置面板：按设计稿重排（模式 / 文案 + 文字颜色 / 排版 / 外观颜色）。
package dev.js.mtrheadlight.machine;
import dev.js.mtrheadlight.ui.LtedField;
import dev.js.mtrheadlight.ui.LtedButton;

import dev.js.mtrheadlight.ColorPickerScreen;
import dev.js.mtrheadlight.dashboard.DashboardCache;
import dev.js.mtrheadlight.ui.LtedUi;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 售票机配置面板（所有款式共用）。
 *
 * <p>版式对照设计稿：模式三键一列；文案输入框下接一行「选择颜色」+ 色块（文字颜色）；
 * 排版（固定 / 滚动 / 华丽，截断 / 缩放放在标签行右侧）与对齐；有外观颜色的款式（福州）
 * 最下面再给一行「选择颜色」+ 色块（面板颜色）。
 */
public final class MachineConfigScreen extends Screen {

    private static final int CONTENT_W = 240;
    private static final int PANEL_W = 260;
    private static final int BTN_H = 20;
    private static final int COL3 = 76;
    private static final int GAP = 6;
    private static final int COL2 = COL3 * 2 + GAP; // 158

    private final BlockPos pos;
    private final List<RouteChoice> routes;
    /** 非空 = 从仪表板「售票机强制覆盖」打开的虚拟配置页：不绑定方块，保存后回到该界面。 */
    private final Screen returnTo;
    private final Consumer<MachineConfig> virtualSave;
    private final int kind;
    private final boolean configured;
    private boolean locked;
    private int btnH = BTN_H;
    private MachineConfig config;

    private final List<ButtonWidget> modeButtons = new ArrayList<>();
    private final List<ButtonWidget> displayButtons = new ArrayList<>();
    private final List<ButtonWidget> fitButtons = new ArrayList<>();
    private final List<ButtonWidget> alignButtons = new ArrayList<>();
    private ButtonWidget textColorButton;
    private ButtonWidget appearanceButton;
    private TextFieldWidget textField;

    private int contentX;
    private int panelX;
    private int panelY;
    private int panelH = 274;
    private int modeLabelY;
    private int textLabelY;
    private int layoutLabelY;
    private int appearanceLabelY;
    private int textColorRowY = -1;
    private int appearanceRowY = -1;

    public MachineConfigScreen(final BlockPos pos, final MachineConfig config,
                               final int kind, final boolean configured) {
        super(kind<0 ? Text.translatable("screen.mtrlte.gate.title") : Text.literal("售票机配置"));
        this.pos = pos;
        this.config = config;
        this.routes = List.of();
        this.returnTo = null;
        this.virtualSave = null;
        this.kind = kind;
        this.configured = configured;
    }

    /** 仪表板里的「强制覆盖」配置页：和单台售票机同一套界面，保存走回调而不是方块坐标。 */
    public MachineConfigScreen(final Screen returnTo, final MachineConfig config,
                               final Consumer<MachineConfig> save) {
        super(Text.literal("售票机配置"));
        this.pos = null;
        this.config = config;
        this.routes = List.of();
        this.returnTo = returnTo;
        this.virtualSave = save;
        this.kind = -1;
        this.configured = false;
    }

    @Override
    protected void init() {
        final boolean led = this.config.supports(MachineConfig.CAP_LED);
        final boolean color = this.config.supports(MachineConfig.CAP_COLOR);

        final boolean gate=this.config.supports(MachineConfig.CAP_GATE);
        final boolean showMode = this.virtualSave == null && (gate || this.config.supports(MachineConfig.CAP_MODE));
        // 窗口矮（如 GUI 缩放 4/5）时收紧行高与间距，保证整个面板（含取消按钮）都落在窗口里。
        final boolean compact = this.height < 312;
        final int rowH = compact ? 16 : BTN_H;
        final int labH = compact ? 9 : 11;
        final int gapAfterField = compact ? 2 : 6;
        final int gapGroup = compact ? 4 : 10;
        final int gapTight = compact ? 2 : 6;
        final int gapCancel = compact ? 4 : 12;
        final int padBottom = compact ? 6 : 10;
        this.btnH = rowH;

        int cursor = compact ? 20 : 26;
        final int modeLabelRel = showMode ? cursor : -1;
        if (showMode) {
            cursor += labH;
        }
        final int modeBtnRel = showMode ? cursor : -1;
        if (showMode) {
            cursor += rowH;
        }
        int textLabelRel = -1;
        int textFieldRel = -1;
        int textColorRel = -1;
        int layoutLabelRel = -1;
        int displayRel = -1;
        int alignRel = -1;
        int fitRel = -1;
        if (led) {
            cursor += showMode ? gapGroup : (compact ? 2 : 4);
            textLabelRel = cursor;
            cursor += labH;
            textFieldRel = cursor;
            cursor += rowH + gapAfterField;
            textColorRel = cursor;
            cursor += rowH + gapGroup;
            layoutLabelRel = cursor;
            cursor += labH;
            displayRel = cursor;
            cursor += rowH + gapTight;
            alignRel = cursor;
            cursor += rowH + gapTight;
            fitRel = cursor;
            cursor += rowH;
        }
        int appearanceLabelRel = -1;
        int appearanceRel = -1;
        if (color) {
            cursor += compact ? 4 : gapGroup;
            appearanceLabelRel = cursor;
            cursor += labH;
            appearanceRel = cursor;
            cursor += rowH;
        }
        cursor += gapCancel;
        final int cancelRel = cursor;
        cursor += rowH;
        this.panelH = cursor + padBottom;

        this.panelX = this.width / 2 - PANEL_W / 2;
        this.panelY = this.height / 2 - this.panelH / 2;
        this.contentX = this.width / 2 - CONTENT_W / 2;

        this.modeLabelY = showMode ? this.panelY + modeLabelRel : -1;
        this.textLabelY = this.panelY + textLabelRel;
        this.layoutLabelY = this.panelY + layoutLabelRel;
        this.appearanceLabelY = this.panelY + appearanceLabelRel;
        this.textColorRowY = this.panelY + textColorRel;
        this.appearanceRowY = this.panelY + appearanceRel;

        final int left = this.contentX;

        // 模式：全局强制覆盖页不显示（只改方块状态，盖不动方块自身的售票交互）
        this.modeButtons.clear();
        if (gate) {
            var button=LtedButton.of(gateLabel(),b->{
                config=config.with(config.mode()==1?0:1,config.colorSource(),config.custom(),config.line(),config.text(),false);
                b.setMessage(gateLabel());
            }).dimensions(left,panelY+modeBtnRel,CONTENT_W,btnH).build();
            addDrawableChild(button);
        } else if (showMode) {
            final String[] modeNames = {"方速", "MTR 原版", "关机"};
            for (int i = 0; i < 3; i++) {
                final int value = i;
                final ButtonWidget button = LtedButton.of(Text.literal(modeNames[i]), b -> {
                    this.config = this.config.with(value, this.config.colorSource(), this.config.custom(),
                            this.config.line(), this.config.text(), false);
                    refresh();
                }).dimensions(left + i * (COL3 + GAP), this.panelY + modeBtnRel, COL3, this.btnH).build();
                button.active = this.config.supports(MachineConfig.CAP_MODE);
                this.modeButtons.add(button);
                this.addDrawableChild(button);
            }
        }

        this.displayButtons.clear();
        this.fitButtons.clear();
        this.alignButtons.clear();
        if (led) {
            this.textField = new LtedField(this.textRenderer, left, this.panelY + textFieldRel,
                    CONTENT_W, this.btnH, Text.literal("屏幕文字"));
            this.textField.setMaxLength(256);
            this.textField.setText(this.config.text());
            this.textField.setChangedListener(s -> this.config = this.config.withText(s));
            this.addDrawableChild(this.textField);

            // 文字颜色：宽按钮 + 色块
            this.textColorButton = LtedButton.of(Text.literal("选择颜色"), b -> this.client.setScreen(
                    new ColorPickerScreen(this, "文字颜色", this.config.textColor(), rgb -> {
                        this.config = this.config.withTextColor(rgb);
                        this.client.setScreen(this);
                    }))).dimensions(left, this.panelY + textColorRel, COL2, this.btnH).build();
            this.addDrawableChild(this.textColorButton);

            // 排版：固定 / 滚动 / 华丽
            final String[] displayNames = {"固定", "滚动", "华丽"};
            for (int i = 0; i < 3; i++) {
                final int value = i;
                final ButtonWidget button = LtedButton.of(Text.literal(displayNames[i]), b -> {
                    this.config = this.config.withDisplayMode(value);
                    refresh();
                }).dimensions(left + i * (COL3 + GAP), this.panelY + displayRel, COL3, this.btnH).build();
                this.displayButtons.add(button);
                this.addDrawableChild(button);
            }

            // 排版后的第三行：缩放 / 截断 / 跨区
            final String[] fitNames = {"缩放", "截断", "跨区"};
            final int[] fitValues = {MachineConfig.FIT_SCALE, MachineConfig.FIT_TRUNCATE,
                    MachineConfig.FIT_OVERFLOW};
            for (int i = 0; i < 3; i++) {
                final int value = fitValues[i];
                final ButtonWidget button = LtedButton.of(Text.literal(fitNames[i]), b -> {
                    this.config = this.config.withFit(value);
                    refresh();
                }).dimensions(left + i * (COL3 + GAP), this.panelY + fitRel, COL3, this.btnH).build();
                this.fitButtons.add(button);
                this.addDrawableChild(button);
            }

            // 对齐：靠左 / 居中 / 靠右
            final String[] alignNames = {"靠左", "居中", "靠右"};
            for (int i = 0; i < 3; i++) {
                final int value = i;
                final ButtonWidget button = LtedButton.of(Text.literal(alignNames[i]), b -> {
                    this.config = this.config.withAlign(value);
                    refresh();
                }).dimensions(left + i * (COL3 + GAP), this.panelY + alignRel, COL3, this.btnH).build();
                this.alignButtons.add(button);
                this.addDrawableChild(button);
            }
        }

        if (color) {
            this.appearanceButton = LtedButton.of(Text.literal("选择颜色"), b -> {
                final int source = this.config.colorSource();
                final int station = stationColorRgb();
                final int line = lineColorRgb();
                this.client.setScreen(new ColorPickerScreen(this, "外观颜色",
                        this.config.custom() & 0xFFFFFF, source, station, line,
                        this.config.stationId(), this.config.lineId(),
                        (newSource, rgb, stationId, stationColor, lineId, lineColor) -> {
                            this.config = this.config.withAppearance(newSource,
                                    newSource == 2 ? rgb : this.config.custom(),
                                    newSource == 1 || lineId != 0L ? lineColor : this.config.line(),
                                    stationId, stationId != 0L ? stationColor : 0, lineId);
                            this.client.setScreen(this);
                        }));
            }).dimensions(left, this.panelY + appearanceRel, COL2, this.btnH).build();
            this.addDrawableChild(this.appearanceButton);
        }

        final ButtonWidget cancel = LtedButton.of(Text.literal("取消"), b -> this.cancelAndClose())
                .dimensions(this.width / 2 - 58, this.panelY + cancelRel, 116, this.btnH).build();
        this.addDrawableChild(cancel);

        refresh();
    }

    @Override
    public void close() {
        final MachineConfig finalConfig = this.config.normalized();
        if (this.virtualSave != null) {
            this.virtualSave.accept(finalConfig);
            if (this.client != null) {
                this.client.setScreen(this.returnTo);
            }
            return;
        }
        final PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(this.pos);
        buf.writeVarInt(finalConfig.mode());
        buf.writeVarInt(finalConfig.colorSource());
        buf.writeInt(finalConfig.custom());
        buf.writeInt(finalConfig.line());
        buf.writeInt(finalConfig.textColor());
        buf.writeString(finalConfig.text(), 256);
        buf.writeVarInt(finalConfig.displayMode());
        buf.writeVarInt(finalConfig.fitMode());
        buf.writeVarInt(finalConfig.align());
        buf.writeLong(finalConfig.stationId());
        buf.writeInt(finalConfig.stationColor());
        buf.writeLong(finalConfig.lineId());
        buf.writeBoolean(this.locked);
        ClientPlayNetworking.send(MachineConfigNet.CHANNEL_SAVE, buf);
        super.close();
    }

    private void cancelAndClose() {
        if (this.virtualSave != null) {
            if (this.client != null) {
                this.client.setScreen(this.returnTo);
            }
            return;
        }
        super.close();
    }

    /** 外观颜色当前预览值：自选 / 线路 / 车站色（取不到就用自选色兜底）。 */
    private int appearanceRgb() {
        if (this.config.colorSource() == 2) {
            return this.config.custom() & 0xFFFFFF;
        }
        if (this.config.colorSource() == 1) {
            return lineColorRgb();
        }
        return stationColorRgb();
    }

    private int stationColorRgb() {
        if (this.kind<0 && this.pos!=null && this.config.stationId()!=0) {
            for (var station:mtr.client.ClientData.STATIONS) if (station.id==this.config.stationId() && (station.color&0xffffff)!=0) return station.color&0xFFFFFF;
        }
        final int chosen = this.config.stationColor() & 0xFFFFFF;
        if (chosen != 0) {
            return chosen;
        }
        try {
            if (this.pos != null && this.client != null && this.client.world != null) {
                final int rgb = dev.js.mtrheadlight.pole.PoleColors.resolve(this.client.world, this.pos) & 0xFFFFFF;
                if (rgb != 0) {
                    return rgb;
                }
            }
        } catch (final Throwable ignored) {
            // 车站色取不到就用白色兜底
        }
        return this.kind<0 && this.pos!=null ? this.config.custom() : 0xFFFFFF;
    }

    private int lineColorRgb() {
        if (this.kind<0 && this.pos!=null) {
            if (this.config.lineId()!=0) {
                for (var route:mtr.client.ClientData.ROUTES) if (route.id==this.config.lineId()) return route.color&0xFFFFFF;
            } else if (this.client!=null && this.client.world!=null) {
                int rgb=dev.js.mtrheadlight.pole.PoleColors.resolveLine(this.client.world,this.pos);
                return rgb==0?this.config.custom():rgb;
            }
        }
        final int chosen = this.config.line() & 0xFFFFFF;
        if (chosen != 0) {
            return chosen;
        }
        try {
            if (this.pos != null && this.client != null && this.client.world != null) {
                final int rgb = dev.js.mtrheadlight.pole.PoleColors.resolveLine(this.client.world, this.pos) & 0xFFFFFF;
                if (rgb != 0) {
                    return rgb;
                }
            }
        } catch (final Throwable ignored) {
            // 线路色取不到就用白色兜底
        }
        return 0xFFFFFF;
    }

    private Text gateLabel() {
        return Text.translatable("screen.mtrlte.lted.toggle",Text.translatable("screen.mtrlte.gate.free"),
                Text.translatable(config.mode()==1?"config.on":"config.off"));
    }

    private void refresh() {
        this.locked = this.virtualSave == null && this.kind >= 0
                && DashboardCache.get().ticketOverridden(this.kind, this.configured);
        final Text lockTip = Text.translatable("screen.mtrlte.locked.tooltip").formatted(Formatting.RED);
        final String[] modeNames = {"方速", "MTR 原版", "关机"};
        for (int i = 0; i < this.modeButtons.size(); i++) {
            this.modeButtons.get(i).setMessage(Text.literal((this.config.mode() == i ? "▶ " : "") + modeNames[i]));
        }
        final String[] displayNames = {"固定", "滚动", "华丽"};
        for (int i = 0; i < this.displayButtons.size(); i++) {
            final ButtonWidget button = this.displayButtons.get(i);
            button.active = !this.locked;
            button.setTooltip(this.locked ? Tooltip.of(lockTip) : null);
            button.setMessage(Text.literal(
                    (this.config.displayMode() == i ? "▶ " : "") + displayNames[i]));
        }
        final boolean notScroll = this.config.displayMode() != MachineConfig.DISPLAY_SCROLL;
        final String[] fitNames = {"缩放", "截断", "跨区"};
        final int[] fitValues = {MachineConfig.FIT_SCALE, MachineConfig.FIT_TRUNCATE,
                MachineConfig.FIT_OVERFLOW};
        for (int i = 0; i < this.fitButtons.size(); i++) {
            final ButtonWidget button = this.fitButtons.get(i);
            button.active = notScroll && !this.locked;
            button.setTooltip(this.locked ? Tooltip.of(lockTip) : null);
            button.setMessage(Text.literal(
                    (this.config.fitMode() == fitValues[i] ? "▶ " : "") + fitNames[i]));
        }
        final String[] alignNames = {"靠左", "居中", "靠右"};
        for (int i = 0; i < this.alignButtons.size(); i++) {
            final ButtonWidget button = this.alignButtons.get(i);
            button.active = notScroll && !this.locked;
            button.setTooltip(this.locked ? Tooltip.of(lockTip) : null);
            button.setMessage(Text.literal((this.config.align() == i ? "▶ " : "") + alignNames[i]));
        }
        if (this.textField != null) {
            this.textField.setEditable(!this.locked);
            this.textField.setTooltip(this.locked ? Tooltip.of(lockTip) : null);
        }
        if (this.textColorButton != null) {
            this.textColorButton.active = !this.locked;
            this.textColorButton.setTooltip(this.locked ? Tooltip.of(lockTip) : null);
        }
        if (this.appearanceButton != null) {
            this.appearanceButton.active = !this.locked;
            this.appearanceButton.setTooltip(this.locked ? Tooltip.of(lockTip) : null);
        }
    }

    @Override
    public void render(final DrawContext context, final int mouseX, final int mouseY, final float delta) {
        LtedUi.overlay(context, this.width, this.height);
        LtedUi.panel(context, this.panelX, this.panelY, PANEL_W, this.panelH);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2,
                this.panelY + 10, 0xFFFFFF);
        if (this.modeLabelY >= 0) {
            Text modeLabel=config.supports(MachineConfig.CAP_GATE)
                    ? Text.translatable(DashboardCache.live().gatesAlwaysOpen()?"screen.mtrlte.gate.global":"screen.mtrlte.gate.local")
                    : Text.literal("模式");
            context.drawTextWithShadow(this.textRenderer,modeLabel,this.contentX,this.modeLabelY,0xAAAAAA);
        }
        if (this.config.supports(MachineConfig.CAP_LED)) {
            context.drawTextWithShadow(this.textRenderer, Text.literal("文案"), this.contentX, this.textLabelY, 0xAAAAAA);
            context.drawTextWithShadow(this.textRenderer, Text.literal("排版"), this.contentX, this.layoutLabelY, 0xAAAAAA);
            drawSwatch(context, this.contentX + COL2 + GAP, this.textColorRowY, this.config.textColor());
        }
        if (this.config.supports(MachineConfig.CAP_COLOR)) {
            context.drawTextWithShadow(this.textRenderer, Text.literal("外观"), this.contentX,
                    this.appearanceLabelY, 0xAAAAAA);
            drawSwatch(context, this.contentX + COL2 + GAP, this.appearanceRowY, appearanceRgb());
        }
        super.render(context, mouseX, mouseY, delta);
    }

    private void drawSwatch(final DrawContext context, final int x, final int y, final int rgb) {
        context.fill(x, y, x + COL3, y + this.btnH, 0xFF000000 | (rgb & 0xFFFFFF));
        context.drawBorder(x, y, COL3, this.btnH, 0xFF9A9A9A);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
