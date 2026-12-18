package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.MachineConfigurable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class FuzhouMachineBlockEntity extends BlockEntity implements MachineConfigurable {
   public static final int MODE_FANGSU = 0;
   public static final int MODE_VANILLA = 1;
   public static final int MODE_OFF = 2;
   public static final int COLOR_STATION = 0;
   public static final int COLOR_LINE = 1;
   public static final int COLOR_CUSTOM = 2;
   public static final String DEFAULT_TEXT = "\u6b63\u5e38\u670d\u52a1";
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
   public static final int DEFAULT_TEXT_COLOR = 3121996;
   private int mode = 1;
   private int colorSource = 0;
   private int customColor = 16777215;
   private int lineColor = 16777215;
   private String ledText = "\u6b63\u5e38\u670d\u52a1";
   private int ledDisplayMode = 1;
   private int ledAlign = 1;
   private int ledFitMode = 0;
   private int ledTextColor = 3121996;
   private long stationId;
   private int stationColor;
   private long lineId;
   private boolean configured;

   public FuzhouMachineBlockEntity(BlockPos pos, BlockState state) {
      super(FuzhouMachines.entityType(), pos, state);
   }

   public int mode() {
      return this.mode;
   }

   public int colorSource() {
      return this.colorSource;
   }

   public int customColor() {
      return this.customColor & 16777215;
   }

   public int lineColor() {
      return this.lineColor & 16777215;
   }

   public String ledText() {
      return this.ledText;
   }

   public boolean ledScroll() {
      return this.ledDisplayMode == 1;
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
      return this.ledTextColor & 16777215;
   }

   public long stationId() {
      return this.stationId;
   }

   public int stationColor() {
      return this.stationColor & 16777215;
   }

   public long lineId() {
      return this.lineId;
   }

   public void applyConfig(int newMode, int newSource, int newCustom, int newLine, String newText, boolean newScroll) {
      this.applyConfig(newMode, newSource, newCustom, newLine, newText, newScroll, 1);
   }

   public void applyConfig(int newMode, int newSource, int newCustom, int newLine, String newText, boolean newScroll, int newAlign) {
      this.applyConfig(newMode, newSource, newCustom, newLine, newText, newScroll ? 1 : 0, newAlign, 0);
   }

   public void applyConfig(int newMode, int newSource, int newCustom, int newLine, String newText, int newDisplayMode, int newAlign, int newFitMode) {
      this.applyConfig(newMode, newSource, newCustom, newLine, this.ledTextColor, newText, newDisplayMode, newAlign, newFitMode);
   }

   public void applyConfig(int newMode, int newSource, int newCustom, int newLine, int newTextColor, String newText, int newDisplayMode, int newAlign, int newFitMode) {
      this.mode = Math.max(0, Math.min(2, newMode));
      this.colorSource = Math.max(0, Math.min(2, newSource));
      this.customColor = newCustom & 16777215;
      this.lineColor = newLine & 16777215;
      this.ledText = newText != null && !newText.isBlank() ? newText : "\u6b63\u5e38\u670d\u52a1";
      this.ledDisplayMode = Math.max(0, Math.min(2, newDisplayMode));
      this.ledAlign = Math.max(0, Math.min(2, newAlign));
      this.ledFitMode = Math.max(0, Math.min(2, newFitMode));
      this.ledTextColor = newTextColor & 16777215;
      if (this.level != null && !this.level.isClientSide) {
         this.setChanged();
         this.sync();
      }

   }

   private void sync() {
      if (this.level != null && !this.level.isClientSide) {
         try {
            BlockState state = this.level.getBlockState(this.worldPosition);
            this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
         } catch (Throwable var2) {
            LteLog.LOGGER.debug("[lte] fuzhou machine could not refresh listeners", var2);
         }

      }
   }

   public void load(CompoundTag nbt) {
      super.load(nbt);
      this.mode = nbt.getInt("MachineMode");
      this.colorSource = nbt.contains("ColorSource") ? nbt.getInt("ColorSource") : 0;
      this.customColor = nbt.contains("CustomColor") ? nbt.getInt("CustomColor") : 16777215;
      this.lineColor = nbt.contains("LineColor") ? nbt.getInt("LineColor") : 16777215;
      this.ledText = nbt.contains("LedText") ? nbt.getString("LedText") : "\u6b63\u5e38\u670d\u52a1";
      this.ledDisplayMode = nbt.contains("LedDisplayMode") ? nbt.getInt("LedDisplayMode") : (nbt.contains("LedScroll") && !nbt.getBoolean("LedScroll") ? 0 : 1);
      this.ledAlign = nbt.contains("LedAlign") ? nbt.getInt("LedAlign") : 1;
      this.ledFitMode = nbt.contains("LedFitMode") ? nbt.getInt("LedFitMode") : 0;
      this.ledTextColor = nbt.contains("LedTextColor") ? nbt.getInt("LedTextColor") : 3121996;
      this.stationId = nbt.getLong("StationId");
      this.stationColor = nbt.getInt("StationColor");
      this.lineId = nbt.getLong("LineId");
      this.configured = nbt.getBoolean("Configured");
   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      nbt.putInt("MachineMode", this.mode);
      nbt.putInt("ColorSource", this.colorSource);
      nbt.putInt("CustomColor", this.customColor);
      nbt.putInt("LineColor", this.lineColor);
      nbt.putString("LedText", this.ledText);
      nbt.putBoolean("LedScroll", this.ledScroll());
      nbt.putInt("LedAlign", this.ledAlign);
      nbt.putInt("LedDisplayMode", this.ledDisplayMode);
      nbt.putInt("LedFitMode", this.ledFitMode);
      nbt.putInt("LedTextColor", this.ledTextColor);
      nbt.putLong("StationId", this.stationId);
      nbt.putInt("StationColor", this.stationColor);
      nbt.putLong("LineId", this.lineId);
      nbt.putBoolean("Configured", this.configured);
   }

   @Nullable
   public Packet<ClientGamePacketListener> getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }

   public MachineConfig machineConfig() {
      return new MachineConfig(this.mode, this.colorSource, this.customColor, this.lineColor, this.ledTextColor, this.ledText, this.ledDisplayMode, this.ledAlign, this.ledFitMode, 7, this.stationId, this.stationColor, this.lineId);
   }

   public boolean machineConfigured() {
      return this.configured;
   }

   public void applyMachineConfig(MachineConfig config) {
      this.applyConfig(config.mode(), config.colorSource(), config.custom(), config.line(), config.textColor(), config.text(), config.displayMode(), config.align(), config.fitMode());
      this.stationId = config.stationId();
      this.stationColor = config.stationColor() & 16777215;
      this.lineId = config.lineId();
      this.configured = true;
      if (this.level != null && !this.level.isClientSide) {
         this.setChanged();
         this.sync();
      }

   }

   public void applyMachineMode(int mode) {
      this.mode = Math.max(0, Math.min(2, mode));
      if (this.level != null && !this.level.isClientSide) {
         this.setChanged();
         this.sync();
      }

   }
}
