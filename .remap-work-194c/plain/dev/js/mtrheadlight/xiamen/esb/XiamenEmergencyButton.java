package dev.js.mtrheadlight.xiamen.esb;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class XiamenEmergencyButton extends HorizontalDirectionalBlock {
   public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
   public static final ResourceLocation BELL_ID = new ResourceLocation("mtrlte", "esb_bell");
   public static SoundEvent BELL;
   private static boolean soundRegistered;

   public static void registerSound() {
      if (!soundRegistered) {
         soundRegistered = true;
         BELL = (SoundEvent)Registry.register(BuiltInRegistries.SOUND_EVENT, BELL_ID, SoundEvent.createVariableRangeEvent(BELL_ID));
      }
   }

   public XiamenEmergencyButton(BlockBehaviour.Properties settings) {
      super(settings);
      this.registerDefaultState((BlockState)((BlockState)this.stateDefinition.any()).setValue(FACING, Direction.NORTH));
   }

   protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING});
   }

   public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
      Direction side = ctx.getClickedFace();
      Direction facing = side.getAxis().isHorizontal() ? side : ctx.getHorizontalDirection().getOpposite();
      return (BlockState)this.defaultBlockState().setValue(FACING, facing);
   }

   public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return shapeFor((Direction)state.getValue(FACING));
   }

   public InteractionResult use(BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResult.PASS;
      } else {
         if (world.isClientSide) {
            world.playSound(player, pos, bell(), SoundSource.BLOCKS, 1.4F, 1.0F);
         }

         return InteractionResult.SUCCESS;
      }
   }

   public static SoundEvent bell() {
      return BELL != null ? BELL : (SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value();
   }

   private static VoxelShape shapeFor(Direction facing) {
      VoxelShape var10000;
      switch (facing) {
         case NORTH:
            var10000 = Block.box(5.5D, 0.0D, 15.8D, 10.5D, 16.0D, 16.0D);
            break;
         case EAST:
            var10000 = Block.box(0.0D, 0.0D, 5.5D, 0.2D, 16.0D, 10.5D);
            break;
         case WEST:
            var10000 = Block.box(15.8D, 0.0D, 5.5D, 16.0D, 16.0D, 10.5D);
            break;
         default:
            var10000 = Block.box(5.5D, 0.0D, 0.0D, 10.5D, 16.0D, 0.2D);
      }

      return var10000;
   }

   public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return shapeFor((Direction)state.getValue(FACING));
   }
}
