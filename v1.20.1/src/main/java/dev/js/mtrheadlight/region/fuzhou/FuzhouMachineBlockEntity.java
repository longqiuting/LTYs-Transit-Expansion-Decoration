// 福州地铁售票机的数据：模式 / 面板颜色数据源 / 自选色 / 线路色 / LED 文字。
package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * 售票机配置。和柱底那套一样：数据在服务端写入、同步给客户端，<b>渲染只读字段</b>。
 *
 * <ul>
 *   <li>{@code mode}：0 = 方速、1 = 原版、2 = 关机（只有行为不同，外观一样；关机用 off 贴图）；</li>
 *   <li>{@code colorSource}：0 = 车站色、1 = 线路色、2 = 玩家自选；</li>
 *   <li>{@code customColor}：自选色（{@code 0xRRGGBB}）；</li>
 *   <li>{@code lineColor}：玩家选的线路色（{@code 0xRRGGBB}）；</li>
 *   <li>{@code ledText}：LED 文字，默认「正常服务」；</li>
 *   <li>{@code ledScroll}：{@code true} = 像 PIDS 那样滚动，{@code false} = 居中固定。</li>
 * </ul>
 */
public class FuzhouMachineBlockEntity extends BlockEntity implements dev.js.mtrheadlight.machine.MachineConfigurable {

    public static final int MODE_FANGSU = 0;
    public static final int MODE_VANILLA = 1;
    public static final int MODE_OFF = 2;

    public static final int COLOR_STATION = 0;
    public static final int COLOR_LINE = 1;
    public static final int COLOR_CUSTOM = 2;

    public static final String DEFAULT_TEXT = "正常服务";

    private static final String TAG_MODE = "MachineMode";
    private static final String TAG_SOURCE = "ColorSource";
    private static final String TAG_CUSTOM = "CustomColor";
    private static final String TAG_LINE = "LineColor";
    private static final String TAG_TEXT = "LedText";
    private static final String TAG_SCROLL = "LedScroll";
    private static final String TAG_ALIGN = "LedAlign";
    private static final String TAG_DISPLAY = "LedDisplayMode";
    private static final String TAG_FIT = "LedFitMode";
    private static final String TAG_TEXT_COLOR = "LedTextColor";
    private static final String TAG_STATION_ID = "StationId";
    private static final String TAG_STATION_COLOR = "StationColor";
    private static final String TAG_LINE_ID = "LineId";
    private static final String TAG_CONFIGURED = "Configured";

    /** LED 文字默认颜色（原来的暗绿）。 */
    public static final int DEFAULT_TEXT_COLOR = 0x2FA34C;

    private int mode = MODE_VANILLA;
    private int colorSource = COLOR_STATION;
    private int customColor = 0xFFFFFF;
    private int lineColor = 0xFFFFFF;
    private String ledText = DEFAULT_TEXT;
    private int ledDisplayMode = dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_SCROLL;
    private int ledAlign = 1;
    private int ledFitMode = dev.js.mtrheadlight.machine.MachineConfig.FIT_TRUNCATE;
    private int ledTextColor = DEFAULT_TEXT_COLOR;
    private long stationId;
    private int stationColor;
    private long lineId;
    private boolean configured;

    public FuzhouMachineBlockEntity(final BlockPos pos, final BlockState state) {
        super(FuzhouMachines.entityType(), pos, state);
    }

    public int mode() {
        return this.mode;
    }

    public int colorSource() {
        return this.colorSource;
    }

    public int customColor() {
        return this.customColor & 0xFFFFFF;
    }

    public int lineColor() {
        return this.lineColor & 0xFFFFFF;
    }

    public String ledText() {
        return this.ledText;
    }

    public boolean ledScroll() {
        return this.ledDisplayMode == dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_SCROLL;
    }

    public int ledDisplayMode() {
        return this.ledDisplayMode;
    }

    public int ledAlign() {
        return this.ledAlign;
    }

    public int ledFitMode() {
        return this.ledFitMode;
    }

    public int ledTextColor() {
        return this.ledTextColor & 0xFFFFFF;
    }

    public long stationId() {
        return this.stationId;
    }

    public int stationColor() {
        return this.stationColor & 0xFFFFFF;
    }

    public long lineId() {
        return this.lineId;
    }

    public void applyConfig(final int newMode, final int newSource, final int newCustom,
                            final int newLine, final String newText, final boolean newScroll) {
        applyConfig(newMode, newSource, newCustom, newLine, newText, newScroll, 1);
    }

    public void applyConfig(final int newMode, final int newSource, final int newCustom,
                            final int newLine, final String newText, final boolean newScroll,
                            final int newAlign) {
        applyConfig(newMode, newSource, newCustom, newLine, newText,
                newScroll ? dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_SCROLL
                        : dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_FIXED,
                newAlign, dev.js.mtrheadlight.machine.MachineConfig.FIT_TRUNCATE);
    }

    public void applyConfig(final int newMode, final int newSource, final int newCustom,
                            final int newLine, final String newText, final int newDisplayMode,
                            final int newAlign, final int newFitMode) {
        applyConfig(newMode, newSource, newCustom, newLine, this.ledTextColor, newText,
                newDisplayMode, newAlign, newFitMode);
    }

    public void applyConfig(final int newMode, final int newSource, final int newCustom,
                            final int newLine, final int newTextColor, final String newText,
                            final int newDisplayMode, final int newAlign, final int newFitMode) {
        this.mode = Math.max(0, Math.min(2, newMode));
        this.colorSource = Math.max(0, Math.min(2, newSource));
        this.customColor = newCustom & 0xFFFFFF;
        this.lineColor = newLine & 0xFFFFFF;
        this.ledText = newText == null || newText.isBlank() ? DEFAULT_TEXT : newText;
        this.ledDisplayMode = Math.max(0, Math.min(2, newDisplayMode));
        this.ledAlign = Math.max(0, Math.min(2, newAlign));
        this.ledFitMode = Math.max(0, Math.min(2, newFitMode));
        this.ledTextColor = newTextColor & 0xFFFFFF;
        if (this.world != null && !this.world.isClient) {
            this.markDirty();
            this.sync();
        }
    }

    /** 服务端 → 客户端同步（只发状态，不需要自定义包）。 */
    private void sync() {
        if (this.world == null || this.world.isClient) {
            return;
        }
        try {
            final BlockState state = this.world.getBlockState(this.pos);
            this.world.updateListeners(this.pos, state, state, 3);
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] fuzhou machine could not refresh listeners", t);
        }
    }

    @Override
    public void readNbt(final NbtCompound nbt) {
        super.readNbt(nbt);
        this.mode = nbt.getInt(TAG_MODE);
        this.colorSource = nbt.contains(TAG_SOURCE) ? nbt.getInt(TAG_SOURCE) : COLOR_STATION;
        this.customColor = nbt.contains(TAG_CUSTOM) ? nbt.getInt(TAG_CUSTOM) : 0xFFFFFF;
        this.lineColor = nbt.contains(TAG_LINE) ? nbt.getInt(TAG_LINE) : 0xFFFFFF;
        this.ledText = nbt.contains(TAG_TEXT) ? nbt.getString(TAG_TEXT) : DEFAULT_TEXT;
        this.ledDisplayMode = nbt.contains(TAG_DISPLAY)
                ? nbt.getInt(TAG_DISPLAY)
                : (!nbt.contains(TAG_SCROLL) || nbt.getBoolean(TAG_SCROLL)
                        ? dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_SCROLL
                        : dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_FIXED);
        this.ledAlign = nbt.contains(TAG_ALIGN) ? nbt.getInt(TAG_ALIGN) : 1;
        this.ledFitMode = nbt.contains(TAG_FIT)
                ? nbt.getInt(TAG_FIT) : dev.js.mtrheadlight.machine.MachineConfig.FIT_TRUNCATE;
        this.ledTextColor = nbt.contains(TAG_TEXT_COLOR) ? nbt.getInt(TAG_TEXT_COLOR) : DEFAULT_TEXT_COLOR;
        this.stationId = nbt.getLong(TAG_STATION_ID);
        this.stationColor = nbt.getInt(TAG_STATION_COLOR);
        this.lineId = nbt.getLong(TAG_LINE_ID);
        this.configured = nbt.getBoolean(TAG_CONFIGURED);
    }

    @Override
    public void writeNbt(final NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putInt(TAG_MODE, this.mode);
        nbt.putInt(TAG_SOURCE, this.colorSource);
        nbt.putInt(TAG_CUSTOM, this.customColor);
        nbt.putInt(TAG_LINE, this.lineColor);
        nbt.putString(TAG_TEXT, this.ledText);
        nbt.putBoolean(TAG_SCROLL, this.ledScroll());
        nbt.putInt(TAG_ALIGN, this.ledAlign);
        nbt.putInt(TAG_DISPLAY, this.ledDisplayMode);
        nbt.putInt(TAG_FIT, this.ledFitMode);
        nbt.putInt(TAG_TEXT_COLOR, this.ledTextColor);
        nbt.putLong(TAG_STATION_ID, this.stationId);
        nbt.putInt(TAG_STATION_COLOR, this.stationColor);
        nbt.putLong(TAG_LINE_ID, this.lineId);
        nbt.putBoolean(TAG_CONFIGURED, this.configured);
    }

    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return this.createNbt();
    }

    // ── 统一配置面板（MachineConfigurable）────────────────────────────────

    /** 这台机器三项全支持：模式 / 颜色数据源 / LED 文字。 */
    @Override
    public dev.js.mtrheadlight.machine.MachineConfig machineConfig() {
        return new dev.js.mtrheadlight.machine.MachineConfig(this.mode, this.colorSource,
                this.customColor, this.lineColor, this.ledTextColor, this.ledText, this.ledDisplayMode,
                this.ledAlign, this.ledFitMode,
                dev.js.mtrheadlight.machine.MachineConfig.CAP_MODE
                        | dev.js.mtrheadlight.machine.MachineConfig.CAP_COLOR
                        | dev.js.mtrheadlight.machine.MachineConfig.CAP_LED,
                this.stationId, this.stationColor, this.lineId);
    }

    @Override
    public boolean machineConfigured() {
        return this.configured;
    }

    @Override
    public void applyMachineConfig(final dev.js.mtrheadlight.machine.MachineConfig config) {
        applyConfig(config.mode(), config.colorSource(), config.custom(), config.line(),
                config.textColor(), config.text(), config.displayMode(), config.align(), config.fitMode());
        this.stationId = config.stationId();
        this.stationColor = config.stationColor() & 0xFFFFFF;
        this.lineId = config.lineId();
        this.configured = true;
        if (this.world != null && !this.world.isClient) {
            this.markDirty();
            this.sync();
        }
    }

    @Override
    public void applyMachineMode(final int mode) {
        this.mode = Math.max(0, Math.min(2, mode));
        if (this.world != null && !this.world.isClient) {
            this.markDirty();
            this.sync();
        }
    }
}
