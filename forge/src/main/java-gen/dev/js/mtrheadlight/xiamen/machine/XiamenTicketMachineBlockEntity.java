package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.MachineConfigurable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import org.jetbrains.annotations.Nullable;

public class XiamenTicketMachineBlockEntity extends BlockEntity implements MachineConfigurable {
   public static final String DEFAULT_SIGN = "\u65e0\u7968\u636e\u6253\u5370|Service Center - No Print";
   private static final String TAG_TEXT = "ScreenText";
   private static final String TAG_SCROLL = "ScreenScroll";
   private static final String TAG_ALIGN = "ScreenAlign";
   private static final String TAG_DISPLAY = "ScreenDisplayMode";
   private static final String TAG_FIT = "ScreenFitMode";
   private static final String TAG_TEXT_COLOR = "ScreenTextColor";
   private static final String TAG_CONFIGURED = "Configured";
   private String screenText = "\u65e0\u7968\u636e\u6253\u5370|Service Center - No Print";
   private int screenDisplayMode = 0;
   private int screenAlign = 1;
   private int screenFitMode = 0;
   private int screenTextColor = 16767037;
   private boolean configured;

   public XiamenTicketMachineBlockEntity(BlockPos pos, BlockState state) {
      this(XiamenMachines.ticketEntityType(), pos, state);
   }

   protected XiamenTicketMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
      super(type, pos, state == null ? Blocks.AIR.defaultBlockState() : state);
      this.screenText = this.defaultText();
      this.screenDisplayMode = this.defaultDisplayMode();
      this.screenTextColor = this.defaultTextColor();
   }

   private String defaultText() {
      BlockState state = this.getBlockState();
      Block var3 = state.getBlock();
      String var10000;
      if (var3 instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock block = (XiamenTicketMachineBlock)var3;
         var10000 = block.defaultScreenText();
      } else {
         var10000 = "\u65e0\u7968\u636e\u6253\u5370|Service Center - No Print";
      }

      return var10000;
   }

   private int defaultDisplayMode() {
      BlockState state = this.getBlockState();
      Block var3 = state.getBlock();
      int var10000;
      if (var3 instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock block = (XiamenTicketMachineBlock)var3;
         var10000 = block.defaultDisplayMode();
      } else {
         var10000 = 0;
      }

      return var10000;
   }

   private int defaultTextColor() {
      BlockState state = this.getBlockState();
      Block var3 = state.getBlock();
      int var10000;
      if (var3 instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock block = (XiamenTicketMachineBlock)var3;
         var10000 = block.defaultTextColor();
      } else {
         var10000 = 16767037;
      }

      return var10000;
   }

   public int screenTextColor() {
      return this.screenTextColor & 16777215;
   }

   public String screenText() {
      return this.screenText;
   }

   public boolean screenScroll() {
      return this.screenDisplayMode == 1;
   }

   public int screenDisplayMode() {
      return this.screenDisplayMode;
   }

   public int screenAlign() {
      return this.screenAlign;
   }

   public int screenFitMode() {
      return this.screenFitMode;
   }

   public boolean hasScreen() {
      BlockState state = this.getBlockState();
      Block var3 = state.getBlock();
      if (var3 instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)var3;
         if (machine.hasLedScreen()) {
            return true;
         }
      }

      return false;
   }

   private BlockPos lowerPos() {
      BlockState state = this.getBlockState();
      return state.hasProperty(XiamenMachineBlock.HALF) && state.getValue(XiamenMachineBlock.HALF) == DoubleBlockHalf.UPPER ? this.worldPosition.below() : this.worldPosition;
   }

   private BlockPos upperPos() {
      return this.lowerPos().above();
   }

   public MachineConfig machineConfig() {
      BlockState state = this.getLevel() != null ? this.getLevel().getBlockState(this.worldPosition) : this.getBlockState();
      Block var4 = state.getBlock();
      int var10000;
      if (var4 instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)var4;
         var10000 = machine.uiOf(state).ordinal();
      } else {
         var10000 = 0;
      }

      int mode = var10000;
      boolean screen = this.hasScreen();
      return new MachineConfig(mode, 0, 16777215, 16777215, this.screenTextColor, screen ? this.screenText : "\u6b63\u5e38\u670d\u52a1", this.screenDisplayMode, this.screenAlign, this.screenFitMode, 1 | (screen ? 4 : 0));
   }

   public void applyMachineConfig(MachineConfig config) {
      MachineConfig safe = config == null ? this.machineConfig().normalized() : config.normalized();
      BlockState state = this.getBlockState();
      Block values = state.getBlock();
      if (values instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)values;
         XiamenTicketMachineBlock.TicketUi[] valuesUi = XiamenTicketMachineBlock.TicketUi.values();
         XiamenTicketMachineBlock.TicketUi ui = valuesUi[Math.max(0, Math.min(valuesUi.length - 1, safe.mode()))];
         BlockPos lower = this.lowerPos();
         BlockPos upper = this.upperPos();
         if (this.level != null && !this.level.isClientSide) {
            for(BlockPos p : new BlockPos[]{lower, upper}) {
               BlockState s = this.level.getBlockState(p);
               if (s.getBlock() == state.getBlock() && s.hasProperty(XiamenTicketMachineBlock.UI)) {
                  this.level.setBlock(p, (BlockState)s.setValue(XiamenTicketMachineBlock.UI, ui), 3);
               }
            }
         }

         if (machine.hasLedScreen()) {
            this.screenText = safe.text() != null && !safe.text().isBlank() ? safe.text() : this.defaultText();
            this.screenDisplayMode = Math.max(0, Math.min(2, safe.displayMode()));
            this.screenAlign = Math.max(0, Math.min(2, safe.align()));
            this.screenFitMode = Math.max(0, Math.min(2, safe.fitMode()));
            this.screenTextColor = safe.textColor() & 16777215;
            XiamenTicketMachineBlockEntity var10000;
            if (this.level == null) {
               var10000 = null;
            } else {
               BlockEntity var17 = this.level.getBlockEntity(this.worldPosition.equals(lower) ? upper : lower);
               if (var17 instanceof XiamenTicketMachineBlockEntity) {
                  XiamenTicketMachineBlockEntity found = (XiamenTicketMachineBlockEntity)var17;
                  var10000 = found;
               } else {
                  var10000 = null;
               }
            }

            XiamenTicketMachineBlockEntity other = var10000;
            if (other != null && other != this) {
               other.screenText = this.screenText;
               other.screenDisplayMode = this.screenDisplayMode;
               other.screenAlign = this.screenAlign;
               other.screenFitMode = this.screenFitMode;
               other.screenTextColor = this.screenTextColor;
               other.configured = true;
               other.setChanged();
               other.sync();
            }

            this.setChanged();
            this.sync();
         }

         this.configured = true;
      }
   }

   public boolean machineConfigured() {
      return this.configured;
   }

   public void applyMachineMode(int mode) {
      BlockState state = this.getBlockState();
      Block values = state.getBlock();
      if (values instanceof XiamenTicketMachineBlock) {
         XiamenTicketMachineBlock machine = (XiamenTicketMachineBlock)values;
         XiamenTicketMachineBlock.TicketUi[] valuesLted = XiamenTicketMachineBlock.TicketUi.values();
         XiamenTicketMachineBlock.TicketUi ui = valuesLted[Math.max(0, Math.min(valuesLted.length - 1, mode))];
         BlockPos lower = this.lowerPos();
         BlockPos upper = this.upperPos();
         if (this.level != null && !this.level.isClientSide) {
            for(BlockPos p : new BlockPos[]{lower, upper}) {
               BlockState s = this.level.getBlockState(p);
               if (s.getBlock() == state.getBlock() && s.hasProperty(XiamenTicketMachineBlock.UI)) {
                  this.level.setBlock(p, (BlockState)s.setValue(XiamenTicketMachineBlock.UI, ui), 3);
               }
            }
         }

      }
   }

   public void applyCopiedConfig(CompoundTag config) {
      if (config != null && this.hasScreen()) {
         String text = config.getString("Text");
         this.screenText = text != null && !text.isBlank() ? text : this.defaultText();
         this.screenDisplayMode = config.contains("DisplayMode") ? config.getInt("DisplayMode") : (config.getBoolean("Scroll") ? 1 : 0);
         this.screenAlign = config.contains("Align") ? config.getInt("Align") : 1;
         this.screenFitMode = config.contains("Fit") ? config.getInt("Fit") : 0;
         this.screenTextColor = config.contains("TextColor") ? config.getInt("TextColor") : this.defaultTextColor();
         if (this.level != null && !this.level.isClientSide) {
            BlockEntity var5 = this.level.getBlockEntity(this.worldPosition.equals(this.lowerPos()) ? this.upperPos() : this.lowerPos());
            XiamenTicketMachineBlockEntity var10000;
            if (var5 instanceof XiamenTicketMachineBlockEntity) {
               XiamenTicketMachineBlockEntity found = (XiamenTicketMachineBlockEntity)var5;
               var10000 = found;
            } else {
               var10000 = null;
            }

            XiamenTicketMachineBlockEntity other = var10000;
            if (other != null && other != this) {
               other.screenText = this.screenText;
               other.screenDisplayMode = this.screenDisplayMode;
               other.screenAlign = this.screenAlign;
               other.screenFitMode = this.screenFitMode;
               other.screenTextColor = this.screenTextColor;
               other.configured = true;
               other.setChanged();
               other.sync();
            }

            this.setChanged();
            this.sync();
         }

         this.configured = true;
      }
   }

   private void sync() {
      if (this.level != null && !this.level.isClientSide) {
         try {
            BlockState state = this.level.getBlockState(this.worldPosition);
            this.level.sendBlockUpdated(this.worldPosition, state, state, 3);
         } catch (Throwable var2) {
            LteLog.LOGGER.debug("[lte] xiamen ticket machine could not refresh listeners", var2);
         }

      }
   }

   public void load(CompoundTag nbt) {
      super.load(nbt);
      this.screenText = nbt.contains("ScreenText") ? nbt.getString("ScreenText") : this.defaultText();
      this.screenDisplayMode = nbt.contains("ScreenDisplayMode") ? nbt.getInt("ScreenDisplayMode") : (nbt.contains("ScreenScroll") ? (nbt.getBoolean("ScreenScroll") ? 1 : 0) : this.defaultDisplayMode());
      this.screenAlign = nbt.contains("ScreenAlign") ? nbt.getInt("ScreenAlign") : 1;
      this.screenFitMode = nbt.contains("ScreenFitMode") ? nbt.getInt("ScreenFitMode") : 0;
      this.screenTextColor = nbt.contains("ScreenTextColor") ? nbt.getInt("ScreenTextColor") : this.defaultTextColor();
      this.configured = nbt.getBoolean("Configured");
   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      nbt.putString("ScreenText", this.screenText);
      nbt.putBoolean("ScreenScroll", this.screenScroll());
      nbt.putInt("ScreenAlign", this.screenAlign);
      nbt.putInt("ScreenDisplayMode", this.screenDisplayMode);
      nbt.putInt("ScreenFitMode", this.screenFitMode);
      nbt.putInt("ScreenTextColor", this.screenTextColor);
      nbt.putBoolean("Configured", this.configured);
   }

   @Nullable
   public Packet<ClientGamePacketListener> getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }
}
