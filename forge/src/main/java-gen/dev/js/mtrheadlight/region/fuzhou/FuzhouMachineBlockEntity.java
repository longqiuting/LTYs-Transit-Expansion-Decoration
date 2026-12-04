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
   private int mode = 1;
   private int colorSource = 0;
   private int customColor = 16777215;
   private int lineColor = 16777215;
   private String ledText = "\u6b63\u5e38\u670d\u52a1";
   private boolean ledScroll = true;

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
      return this.ledScroll;
   }

   public void applyConfig(int newMode, int newSource, int newCustom, int newLine, String newText, boolean newScroll) {
      this.mode = Math.max(0, Math.min(2, newMode));
      this.colorSource = Math.max(0, Math.min(2, newSource));
      this.customColor = newCustom & 16777215;
      this.lineColor = newLine & 16777215;
      this.ledText = newText == null ? "\u6b63\u5e38\u670d\u52a1" : newText;
      this.ledScroll = newScroll;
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
      this.ledScroll = !nbt.contains("LedScroll") || nbt.getBoolean("LedScroll");
   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      nbt.putInt("MachineMode", this.mode);
      nbt.putInt("ColorSource", this.colorSource);
      nbt.putInt("CustomColor", this.customColor);
      nbt.putInt("LineColor", this.lineColor);
      nbt.putString("LedText", this.ledText);
      nbt.putBoolean("LedScroll", this.ledScroll);
   }

   @Nullable
   public Packet<ClientGamePacketListener> getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }

   public MachineConfig machineConfig() {
      return new MachineConfig(this.mode, this.colorSource, this.customColor, this.lineColor, this.ledText, this.ledScroll, 7);
   }

   public void applyMachineConfig(MachineConfig config) {
      this.applyConfig(config.mode(), config.colorSource(), config.custom(), config.line(), config.text(), config.scroll());
   }
}
