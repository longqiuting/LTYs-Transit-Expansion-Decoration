// 所有售票机共用的一份配置：模式、面板颜色、文字颜色、屏幕文字 / 显示类型 / 对齐 / 适应方式。
package dev.js.mtrheadlight.machine;

import net.minecraft.nbt.NbtCompound;

/**
 * 售票机的统一配置。
 *
 * @param mode         0 = 方速界面，1 = 原版界面，2 = 关机
 * @param colorSource  0 = 车站色，1 = 线路色，2 = 玩家自选
 * @param custom       自选色（0xRRGGBB）
 * @param line         选中的线路色（0xRRGGBB）
 * @param textColor    屏幕文字颜色（0xRRGGBB）
 * @param text         屏幕文字（中英双行用 {@code |} 分隔，多句用 {@code [句][句]}）
 * @param displayMode  显示类型：0 = 固定（5s 切句），1 = 滚动，2 = 华丽（擦除 + 渐显）
 * @param align        固定/华丽的水平对齐：0 = 靠左，1 = 居中，2 = 靠右
 * @param fitMode      单句适应屏幕：0 = 截断（超长显示……），1 = 缩放（缩放到最合适大小），2 = 跨区
 * @param caps         这台机器支持的配置项（{@link #CAP_MODE} 等按位或）
 * @param stationId    选中的车站 id（0 = 没指定，按机器所在车站）
 * @param stationColor 选中车站的颜色（0 = 没指定，按机器所在车站）
 * @param lineId       选中的线路 id（0 = 没指定）
 */
public record MachineConfig(int mode, int colorSource, int custom, int line, int textColor,
                            String text, int displayMode, int align, int fitMode, int caps,
                            long stationId, int stationColor, long lineId) {

    public static final int CAP_MODE = 1;
    public static final int CAP_COLOR = 2;
    public static final int CAP_LED = 4;
    // Gate configuration uses the mode field for the local free-passage flag only.
    public static final int CAP_GATE = 8;

    public static final String DEFAULT_TEXT = "正常服务";
    public static final String DEFAULT_CN = "无票据打印";
    public static final String DEFAULT_EN = "Service Center - No Print";
    public static final String DEFAULT_SIGN = DEFAULT_CN + "|" + DEFAULT_EN;
    public static final int DEFAULT_TEXT_COLOR = 0xFFD83D;
    public static final int ALIGN_LEFT = 0;
    public static final int ALIGN_CENTER = 1;
    public static final int ALIGN_RIGHT = 2;
    public static final int DISPLAY_FIXED = 0;
    public static final int DISPLAY_SCROLL = 1;
    public static final int DISPLAY_FANCY = 2;
    public static final int FIT_TRUNCATE = 0;
    public static final int FIT_SCALE = 1;
    /** 跨区：不截断也不缩放，超出屏幕的文字照常画出去。 */
    public static final int FIT_OVERFLOW = 2;

    /** 旧构造器（没有单独选车站/线路）：三个新字段默认 0。 */
    public MachineConfig(final int mode, final int colorSource, final int custom, final int line,
                         final int textColor, final String text, final int displayMode,
                         final int align, final int fitMode, final int caps) {
        this(mode, colorSource, custom, line, textColor, text, displayMode, align, fitMode, caps,
                0L, 0, 0L);
    }

    public boolean supports(final int cap) {
        return (this.caps & cap) != 0;
    }

    /** 是否滚动类型（兼容旧调用）。 */
    public boolean scroll() {
        return this.displayMode == DISPLAY_SCROLL;
    }

    /** 换模式 / 颜色 / 文字，保留文字颜色 / 显示类型 / 对齐 / 适应方式 / 车站线路选择。 */
    public MachineConfig with(final int newMode, final int newSource, final int newCustom,
                              final int newLine, final String newText, final boolean ignoredScroll) {
        return new MachineConfig(newMode, newSource, newCustom, newLine, this.textColor, newText,
                this.displayMode, this.align, this.fitMode, this.caps,
                this.stationId, this.stationColor, this.lineId);
    }

    public MachineConfig withText(final String newText) {
        return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor,
                newText, this.displayMode, this.align, this.fitMode, this.caps,
                this.stationId, this.stationColor, this.lineId);
    }

    public MachineConfig withTextColor(final int newTextColor) {
        return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, newTextColor & 0xFFFFFF,
                this.text, this.displayMode, this.align, this.fitMode, this.caps,
                this.stationId, this.stationColor, this.lineId);
    }

    public MachineConfig withDisplayMode(final int newDisplayMode) {
        return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor,
                this.text, newDisplayMode, this.align, this.fitMode, this.caps,
                this.stationId, this.stationColor, this.lineId);
    }

    public MachineConfig withAlign(final int newAlign) {
        return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor,
                this.text, this.displayMode, newAlign, this.fitMode, this.caps,
                this.stationId, this.stationColor, this.lineId);
    }

    public MachineConfig withFit(final int newFitMode) {
        return new MachineConfig(this.mode, this.colorSource, this.custom, this.line, this.textColor,
                this.text, this.displayMode, this.align, newFitMode, this.caps,
                this.stationId, this.stationColor, this.lineId);
    }

    /** 换颜色来源 + 选中的车站/线路。 */
    public MachineConfig withAppearance(final int newSource, final int newCustom, final int newLine,
                                        final long newStationId, final int newStationColor,
                                        final long newLineId) {
        return new MachineConfig(this.mode, newSource, newCustom & 0xFFFFFF, newLine & 0xFFFFFF,
                this.textColor, this.text, this.displayMode, this.align, this.fitMode, this.caps,
                newStationId, newStationColor & 0xFFFFFF, newLineId);
    }

    /** 归一化：越界值收敛；空白文字留给各自机器回落到自己的默认文案。 */
    public MachineConfig normalized() {
        return new MachineConfig(clamp(this.mode, 0, 2), clamp(this.colorSource, 0, 2),
                this.custom & 0xFFFFFF, this.line & 0xFFFFFF,
                this.textColor & 0xFFFFFF,
                this.text == null ? "" : this.text,
                clamp(this.displayMode, DISPLAY_FIXED, DISPLAY_FANCY),
                clamp(this.align, ALIGN_LEFT, ALIGN_RIGHT),
                clamp(this.fitMode, FIT_TRUNCATE, FIT_OVERFLOW),
                this.caps,
                Math.max(0L, this.stationId), this.stationColor & 0xFFFFFF, Math.max(0L, this.lineId));
    }

    private static int clamp(final int value, final int min, final int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** 存档用（全局强制覆盖配置存在仪表板世界数据里）。 */
    public NbtCompound toNbt() {
        final NbtCompound nbt = new NbtCompound();
        nbt.putInt("Mode", this.mode);
        nbt.putInt("ColorSource", this.colorSource);
        nbt.putInt("Custom", this.custom);
        nbt.putInt("Line", this.line);
        nbt.putInt("TextColor", this.textColor);
        nbt.putString("Text", this.text == null ? "" : this.text);
        nbt.putInt("DisplayMode", this.displayMode);
        nbt.putInt("Align", this.align);
        nbt.putInt("FitMode", this.fitMode);
        nbt.putInt("Caps", this.caps);
        nbt.putLong("StationId", this.stationId);
        nbt.putInt("StationColor", this.stationColor);
        nbt.putLong("LineId", this.lineId);
        return nbt;
    }

    public static MachineConfig fromNbt(final NbtCompound nbt, final int defaultCaps) {
        if (nbt == null) {
            return null;
        }
        return new MachineConfig(
                nbt.getInt("Mode"), nbt.getInt("ColorSource"), nbt.getInt("Custom"),
                nbt.getInt("Line"), nbt.getInt("TextColor"), nbt.getString("Text"),
                nbt.getInt("DisplayMode"), nbt.getInt("Align"), nbt.getInt("FitMode"),
                nbt.contains("Caps") ? nbt.getInt("Caps") : defaultCaps,
                nbt.getLong("StationId"), nbt.getInt("StationColor"), nbt.getLong("LineId"))
                .normalized();
    }
}
