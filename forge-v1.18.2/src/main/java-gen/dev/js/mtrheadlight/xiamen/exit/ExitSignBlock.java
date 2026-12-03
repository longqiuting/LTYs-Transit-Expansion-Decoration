package dev.js.mtrheadlight.xiamen.exit;

import mtr.Items;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ExitSignBlock extends Block {
   public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
   public static final IntegerProperty ARROW = IntegerProperty.create("arrow", 0, 2);

   private static VoxelShape shapeFor(Direction facing) {
      VoxelShape var10000;
      switch (facing) {
         case SOUTH:
            var10000 = Block.box(4.5D, 4.0D, 0.0D, 11.5D, 7.0D, 0.5D);
            break;
         case NORTH:
            var10000 = Block.box(4.5D, 4.0D, 15.5D, 11.5D, 7.0D, 16.0D);
            break;
         case EAST:
            var10000 = Block.box(0.0D, 4.0D, 4.5D, 0.5D, 7.0D, 11.5D);
            break;
         default:
            var10000 = Block.box(15.5D, 4.0D, 4.5D, 16.0D, 7.0D, 11.5D);
      }

      return var10000;
   }

   public ExitSignBlock(BlockBehaviour.Properties settings) {
      super(settings);
      this.registerDefaultState((BlockState)((BlockState)((BlockState)this.stateDefinition.any()).setValue(FACING, Direction.NORTH)).setValue(ARROW, 0));
   }

   protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING, ARROW});
   }

   public BlockState getStateForPlacement(BlockPlaceContext ctx) {
      Direction side = ctx.getClickedFace();
      Direction facing = side.getAxis().isHorizontal() ? side : ctx.getHorizontalDirection().getOpposite();
      return (BlockState)this.defaultBlockState().setValue(FACING, facing);
   }

   public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return shapeFor((Direction)state.getValue(FACING));
   }

   public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return shapeFor((Direction)state.getValue(FACING));
   }

   public boolean propagatesSkylightDown(BlockState state, BlockGetter world, BlockPos pos) {
      return true;
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else if (!player.isHolding((Item)Items.BRUSH.get())) {
         return InteractionResult.PASS;
      } else {
         if (!world.isClientSide) {
            int arrow = (state.getValue(ARROW) + 1) % 3;
            world.setBlock(pos, (BlockState)state.setValue(ARROW, arrow), 3);
            if (player instanceof ServerPlayer) {
               ServerPlayer serverPlayer = (ServerPlayer)player;
               serverPlayer.displayClientMessage(new TranslatableComponent("message.mtrlte.exit_sign.arrow." + arrow), true);
            }
         }

         return InteractionResult.sidedSuccess(world.isClientSide);
      }
   }

   public BlockState rotate(BlockState state, Rotation rotation) {
      return (BlockState)state.setValue(FACING, rotation.rotate((Direction)state.getValue(FACING)));
   }

   public BlockState mirror(BlockState state, Mirror mirror) {
      return state.rotate(mirror.getRotation((Direction)state.getValue(FACING)));
   }
}
