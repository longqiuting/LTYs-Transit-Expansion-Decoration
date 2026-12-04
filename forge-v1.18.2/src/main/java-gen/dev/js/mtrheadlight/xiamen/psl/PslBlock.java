package dev.js.mtrheadlight.xiamen.psl;

import mtr.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.StateDefinition.Builder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class PslBlock extends HorizontalDirectionalBlock implements EntityBlock {
   public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
   public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
   public static final BooleanProperty POWER = BooleanProperty.create("power");
   public static final IntegerProperty ARROW = IntegerProperty.create("arrow", 0, 3);
   private static final float[] SHAPE = new float[]{2.0F, 0.0F, 0.0F, 14.0F, 16.0F, 8.0F};

   public PslBlock(Properties settings) {
      super(settings);
      this.registerDefaultState((BlockState)((BlockState)((BlockState)((BlockState)((BlockState)this.stateDefinition.any()).setValue(FACING, Direction.NORTH)).setValue(HALF, DoubleBlockHalf.LOWER)).setValue(POWER, true)).setValue(ARROW, 0));
   }

   public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
      return world.isClientSide ? null : (w, p0, st, be) -> {
         if (be instanceof PslBlockEntity) {
            PslBlockEntity psl = (PslBlockEntity)be;
            PslBlockEntity.tick(w, p0, st, psl);
         }

      };
   }

   protected void createBlockStateDefinition(Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING, HALF, POWER, ARROW});
   }

   @Nullable
   public BlockState getStateForPlacement(BlockPlaceContext ctx) {
      return (BlockState)((BlockState)this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite())).setValue(HALF, DoubleBlockHalf.LOWER);
   }

   public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
      world.setBlock(pos.above(), (BlockState)state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
      if (!world.isClientSide) {
         BlockEntity var7 = world.getBlockEntity(pos.above());
         if (var7 instanceof PslBlockEntity) {
            PslBlockEntity psl = (PslBlockEntity)var7;
            psl.bindPlatform(world, pos);
         }
      }

   }

   public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean moved) {
      if (!state.is(newState.getBlock()) && state.hasProperty(HALF)) {
         BlockPos other = state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.above();
         if (world.getBlockState(other).is(this)) {
            world.setBlock(other, Blocks.AIR.defaultBlockState(), 3);
         }
      }

      super.onRemove(state, world, pos, newState, moved);
   }

   public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return shapeFor((Direction)state.getValue(FACING));
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   @Nullable
   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new PslBlockEntity(pos, state);
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else {
         boolean upper = state.getValue(HALF) == DoubleBlockHalf.UPPER;
         BlockPos upperPos = upper ? pos : pos.above();
         if (player.isHolding((Item)Items.BRUSH.get())) {
            if (world.isClientSide) {
               return InteractionResult.SUCCESS;
            } else {
               BlockState upperState = world.getBlockState(upperPos);
               if (upper) {
                  boolean power = !upperState.getValue(POWER);
                  setBoth(world, upperPos, (BlockState)upperState.setValue(POWER, power));
                  player.displayClientMessage(new TranslatableComponent(power ? "message.mtrlte.psl.power_on" : "message.mtrlte.psl.power_off"), true);
               } else {
                  int arrow = (upperState.getValue(ARROW) + 1) % 4;
                  setBoth(world, upperPos, (BlockState)upperState.setValue(ARROW, arrow));
                  player.displayClientMessage(new TranslatableComponent("message.mtrlte.psl.arrow." + arrow), true);
               }

               return InteractionResult.SUCCESS;
            }
         } else if (!state.getValue(POWER)) {
            if (!world.isClientSide) {
               player.displayClientMessage(new TranslatableComponent("message.mtrlte.psl.powered_off"), true);
            }

            return InteractionResult.SUCCESS;
         } else if (world.isClientSide) {
            return InteractionResult.SUCCESS;
         } else {
            if (player instanceof ServerPlayer) {
               ServerPlayer serverPlayer = (ServerPlayer)player;
               PslNet.open(serverPlayer, upperPos);
            }

            return InteractionResult.SUCCESS;
         }
      }
   }

   public static void setBoth(Level world, BlockPos upperPos, BlockState state) {
      world.setBlock(upperPos, (BlockState)state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
      world.setBlock(upperPos.below(), (BlockState)state.setValue(HALF, DoubleBlockHalf.LOWER), 3);
   }

   private static VoxelShape shapeFor(Direction facing) {
      VoxelShape var10000;
      switch(facing) {
      case SOUTH:
         var10000 = Block.box(2.0D, 0.0D, 0.0D, 14.0D, 16.0D, 8.5D);
         break;
      case NORTH:
         var10000 = Block.box(2.0D, 0.0D, 7.5D, 14.0D, 16.0D, 16.0D);
         break;
      case EAST:
         var10000 = Block.box(0.0D, 0.0D, 2.0D, 8.5D, 16.0D, 14.0D);
         break;
      default:
         var10000 = Block.box(7.5D, 0.0D, 2.0D, 16.0D, 16.0D, 14.0D);
      }

      return var10000;
   }
}
