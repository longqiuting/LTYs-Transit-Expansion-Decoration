package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.machine.MachineConfigNet;
import dev.js.mtrheadlight.rawmodel.RawModelJson;
import dev.js.mtrheadlight.xiamen.machine.FangsuTicketUi;
import java.util.List;
import mtr.Items;
import mtr.packet.PacketTrainDataGuiServer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public final class FuzhouMachineBlock extends BaseEntityBlock {
   public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
   public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
   private static final float[] FALLBACK_BOX = new float[]{0.0F, 0.0F, 0.0F, 16.0F, 16.0F, 16.0F};
   private final VoxelShape[] lowerShapes = new VoxelShape[4];
   private final VoxelShape[] upperShapes = new VoxelShape[4];

   public FuzhouMachineBlock(Properties settings) {
      super(settings);
      this.registerDefaultState((BlockState)((BlockState)((BlockState)this.stateDefinition.any()).setValue(FACING, Direction.NORTH)).setValue(HALF, DoubleBlockHalf.LOWER));
      float[] lower = boxOf("fuzhou_machine_bottom", 0.0F);
      float[] upper = boxOf("fuzhou_machine_top", 0.0F);

      for(int i = 0; i < 4; ++i) {
         this.lowerShapes[i] = rotatedBox(lower, i);
         this.upperShapes[i] = rotatedBox(upper, i);
      }

   }

   private static float[] boxOf(String rawModel, float dy) {
      float[] b = RawModelJson.bounds(RawModelJson.id(rawModel));
      return b == null ? FALLBACK_BOX : new float[]{b[0], b[1] + dy, b[2], b[3], b[4] + dy, b[5]};
   }

   public static boolean isUpper(BlockState state) {
      return state.hasProperty(HALF) && state.getValue(HALF) == DoubleBlockHalf.UPPER;
   }

   public String rawModel(BlockState state) {
      return isUpper(state) ? "fuzhou_machine_top" : "fuzhou_machine_bottom";
   }

   public String colorModel(BlockState state) {
      return isUpper(state) ? "fuzhou_machine_top_color" : "fuzhou_machine_bottom_color";
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.INVISIBLE;
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING, HALF});
   }

   @Nullable
   public BlockState getStateForPlacement(BlockPlaceContext ctx) {
      return (BlockState)((BlockState)this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite())).setValue(HALF, DoubleBlockHalf.LOWER);
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
      world.setBlock(pos.above(), (BlockState)state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
      BlockEntity nbt = world.getBlockEntity(pos.above());
      if (nbt instanceof FuzhouMachineBlockEntity) {
         FuzhouMachineBlockEntity machine = (FuzhouMachineBlockEntity)nbt;
         CompoundTag nbtLted = itemStack.getTag();
         if (nbtLted != null && nbtLted.contains("MachineConfig")) {
            CompoundTag config = nbtLted.getCompound("MachineConfig");
            int displayMode = config.contains("DisplayMode") ? config.getInt("DisplayMode") : (config.getBoolean("Scroll") ? 1 : 0);
            machine.applyConfig(config.getInt("Mode"), config.getInt("Source"), config.getInt("Custom"), config.getInt("Line"), config.contains("TextColor") ? config.getInt("TextColor") : machine.ledTextColor(), config.getString("Text"), displayMode, config.contains("Align") ? config.getInt("Align") : 1, config.contains("Fit") ? config.getInt("Fit") : 0);
         } else {
            machine.applyConfig(FangsuTicketUi.loaded() ? 0 : 1, machine.colorSource(), machine.customColor(), machine.lineColor(), machine.ledTextColor(), machine.ledText(), machine.ledDisplayMode(), machine.ledAlign(), machine.ledFitMode());
         }
      }
   }

   public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean moved) {
      if (!state.is(newState.getBlock()) && state.hasProperty(HALF)) {
         BlockPos other = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
         BlockState otherState = world.getBlockState(other);
         if (otherState.is(this)) {
            world.setBlock(other, Blocks.AIR.defaultBlockState(), 3);
         }
      }

      super.onRemove(state, world, pos, newState, moved);
   }

   public ItemStack getCloneItemStack(BlockGetter world, BlockPos pos, BlockState state) {
      return new ItemStack(FuzhouMachines.item());
   }

   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new FuzhouMachineBlockEntity(pos, state);
   }

   public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      int index = ((Direction)state.getValue(FACING)).get2DDataValue();
      return isUpper(state) ? this.upperShapes[index] : this.lowerShapes[index];
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      BlockPos machinePos = isUpper(state) ? pos : pos.above();
      if (player.getItemInHand(hand).is((Item)Items.BRUSH.get())) {
         if (world.isClientSide) {
            return InteractionResult.SUCCESS;
         } else {
            if (player instanceof ServerPlayer) {
               ServerPlayer serverPlayer = (ServerPlayer)player;
               MachineConfigNet.open(serverPlayer, machinePos);
            }

            return InteractionResult.SUCCESS;
         }
      } else {
         BlockEntity var10 = world.getBlockEntity(machinePos);
         int var10000;
         if (var10 instanceof FuzhouMachineBlockEntity) {
            FuzhouMachineBlockEntity machine = (FuzhouMachineBlockEntity)var10;
            var10000 = machine.mode();
         } else {
            var10000 = 0;
         }

         int rawMode = var10000;
         int mode = rawMode == 0 && !FangsuTicketUi.loaded() ? 1 : rawMode;
         if (mode == 2) {
            if (!world.isClientSide) {
               player.displayClientMessage(Component.translatable("message.mtrlte.ticket_machine.powered_off"), true);
            }

            return InteractionResult.SUCCESS;
         } else if (mode == 0) {
            if (world.isClientSide) {
               if (FangsuTicketUi.open(Component.translatable("screen.mtrlte.ticket_machine_fuzhou"), pos)) {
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

   public void appendHoverText(ItemStack stack, BlockGetter world, List<Component> tooltip, TooltipFlag context) {
      tooltip.add(Component.translatable("tooltip.mtrlte.fuzhou_ticket_machine").withStyle(ChatFormatting.GRAY));
   }

   private static VoxelShape rotatedBox(float[] b, int quarterTurns) {
      double x1 = (double)b[0];
      double y1 = (double)b[1];
      double z1 = (double)b[2];
      double x2 = (double)b[3];
      double y2 = (double)b[4];
      double z2 = (double)b[5];

      for(int i = 0; i < quarterTurns; ++i) {
         double nx1 = 16.0D - z2;
         double nx2 = 16.0D - z1;
         z1 = x1;
         z2 = x2;
         x1 = nx1;
         x2 = nx2;
      }

      return Block.box(x1, y1, z1, x2, y2, z2);
   }
}
