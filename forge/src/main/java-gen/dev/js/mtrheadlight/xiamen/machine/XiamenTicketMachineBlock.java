package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.machine.MachineConfigNet;
import mtr.Items;
import mtr.packet.PacketTrainDataGuiServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;

public class XiamenTicketMachineBlock extends XiamenMachineBlock implements EntityBlock {
   public static final EnumProperty<XiamenTicketMachineBlock.TicketUi> UI = EnumProperty.create("ui", XiamenTicketMachineBlock.TicketUi.class);
   private static final double[] LOWER_BOX = new double[]{0.0D, 16.0D, 0.0D, 16.0D};
   private static final double[] UPPER_BOX = new double[]{0.0D, 16.0D, 0.0D, 16.0D};

   public XiamenTicketMachineBlock(Properties settings) {
      this(settings, LOWER_BOX, UPPER_BOX, "tooltip.mtrlte.ticket_machine_xiamen");
   }

   protected XiamenTicketMachineBlock(Properties settings, double[] lowerBox, double[] upperBox, String tooltipKey) {
      super(settings.lightLevel((state) -> state.hasProperty(UI) && ((XiamenTicketMachineBlock.TicketUi)state.getValue(UI)).poweredOff() ? 0 : screenGlowOf(state)), lowerBox, upperBox, tooltipKey);
   }

   public static XiamenTicketMachineBlock.TicketUi defaultUi() {
      return FangsuTicketUi.loaded() ? XiamenTicketMachineBlock.TicketUi.FANGSU : XiamenTicketMachineBlock.TicketUi.VANILLA;
   }

   protected String screenTitleKey() {
      return "screen.mtrlte.ticket_machine";
   }

   public boolean hasLedScreen() {
      return true;
   }

   public String defaultScreenText() {
      return "\u65e0\u7968\u636e\u6253\u5370|Service Center - No Print";
   }

   public int defaultTextColor() {
      return 16767037;
   }

   public int defaultDisplayMode() {
      return 0;
   }

   public RenderShape getRenderShape(BlockState state) {
      return this.hasLedScreen() ? RenderShape.INVISIBLE : super.getRenderShape(state);
   }

   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new XiamenTicketMachineBlockEntity(pos, state);
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      super.createBlockStateDefinition(builder);
      builder.add(new Property[]{UI});
   }

   public BlockState getStateForPlacement(BlockPlaceContext ctx) {
      BlockState placed = super.getStateForPlacement(ctx);
      return placed == null ? null : (BlockState)placed.setValue(UI, defaultUi());
   }

   public XiamenTicketMachineBlock.TicketUi uiOf(BlockState state) {
      XiamenTicketMachineBlock.TicketUi ui = state.hasProperty(UI) ? (XiamenTicketMachineBlock.TicketUi)state.getValue(UI) : XiamenTicketMachineBlock.TicketUi.VANILLA;
      return ui == XiamenTicketMachineBlock.TicketUi.FANGSU && !FangsuTicketUi.loaded() ? XiamenTicketMachineBlock.TicketUi.VANILLA : ui;
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else {
         BlockPos base = lowerPos(state, pos);
         if (player.isHolding((Item)Items.BRUSH.get())) {
            if (world.isClientSide) {
               return InteractionResult.SUCCESS;
            } else {
               if (player instanceof ServerPlayer) {
                  ServerPlayer serverPlayer = (ServerPlayer)player;
                  ensureTicketEntities(world, base);
                  MachineConfigNet.open(serverPlayer, pos);
               }

               return InteractionResult.SUCCESS;
            }
         } else if (((XiamenTicketMachineBlock.TicketUi)state.getValue(UI)).poweredOff()) {
            if (!world.isClientSide) {
               player.displayClientMessage(Component.translatable("message.mtrlte.ticket_machine.powered_off"), true);
            }

            return InteractionResult.SUCCESS;
         } else if (state.getValue(UI) == XiamenTicketMachineBlock.TicketUi.FANGSU && FangsuTicketUi.loaded()) {
            if (world.isClientSide) {
               if (FangsuTicketUi.open(Component.translatable(this.screenTitleKey()), base)) {
                  return InteractionResult.SUCCESS;
               } else {
                  player.displayClientMessage(Component.translatable("message.mtrlte.ticket_machine.client_missing"), true);
                  return InteractionResult.SUCCESS;
               }
            } else {
               if (!FangsuTicketUi.loaded()) {
                  openVanilla(world, player);
               }

               return InteractionResult.SUCCESS;
            }
         } else if (world.isClientSide) {
            return InteractionResult.SUCCESS;
         } else {
            openVanilla(world, player);
            return InteractionResult.SUCCESS;
         }
      }
   }

   private static void openVanilla(Level world, Player player) {
      if (player instanceof ServerPlayer) {
         ServerPlayer serverPlayer = (ServerPlayer)player;
         PacketTrainDataGuiServer.openTicketMachineScreenS2C(world, serverPlayer);
      }

   }

   private static void setUi(Level world, BlockPos base, XiamenTicketMachineBlock.TicketUi ui) {
      for(BlockPos p : new BlockPos[]{base, base.above()}) {
         BlockState s = world.getBlockState(p);
         if (s.getBlock() instanceof XiamenTicketMachineBlock) {
            world.setBlock(p, (BlockState)s.setValue(UI, ui), 3);
         }
      }

   }

   private static void ensureTicketEntities(Level world, BlockPos lower) {
      if (world != null && !world.isClientSide) {
         for(BlockPos p : new BlockPos[]{lower, lower.above()}) {
            BlockState s = world.getBlockState(p);
            Block be = s.getBlock();
            if (be instanceof XiamenTicketMachineBlock) {
               XiamenTicketMachineBlock block = (XiamenTicketMachineBlock)be;
               if (world.getChunk(p).getBlockEntity(p) == null) {
                  BlockEntity beLted = block.newBlockEntity(p, s);
                  if (beLted != null) {
                     world.setBlockEntity(beLted);
                     world.sendBlockUpdated(p, s, s, 3);
                  }
               }
            }
         }

      }
   }

   public static enum TicketUi implements StringRepresentable {
      FANGSU("fangsu"),
      VANILLA("vanilla"),
      ECO("eco");

      private final String name;

      private TicketUi(final String name) {
         this.name = name;
      }

      public String getSerializedName() {
         return this.name;
      }

      public XiamenTicketMachineBlock.TicketUi next() {
         XiamenTicketMachineBlock.TicketUi var10000;
         switch(this.ordinal()) {
         case 0:
            var10000 = VANILLA;
            break;
         case 1:
            var10000 = ECO;
            break;
         case 2:
            var10000 = FANGSU;
            break;
         default:
            throw new IncompatibleClassChangeError();
         }

         return var10000;
      }

      public boolean poweredOff() {
         return this == ECO;
      }
   }
}
