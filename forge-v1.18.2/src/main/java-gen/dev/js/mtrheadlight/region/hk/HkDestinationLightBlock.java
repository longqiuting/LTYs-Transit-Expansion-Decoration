package dev.js.mtrheadlight.region.hk;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class HkDestinationLightBlock extends HorizontalDirectionalBlock implements EntityBlock {
   public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
   private static final float[] SHAPE = new float[]{0.2F, 14.0F, 0.0F, 15.8F, 16.0F, 2.0F};

   public HkDestinationLightBlock(BlockBehaviour.Properties settings) {
      super(settings);
      this.registerDefaultState((BlockState)((BlockState)this.stateDefinition.any()).setValue(FACING, Direction.NORTH));
   }

   protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
      builder.add(new Property[]{FACING});
   }

   public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
      return (BlockState)this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection());
   }

   public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return rotated(SHAPE, (Direction)state.getValue(FACING));
   }

   public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return Shapes.empty();
   }

   public RenderShape getRenderShape(BlockState state) {
      return RenderShape.MODEL;
   }

   public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new HkDestinationLightBlockEntity(pos, state);
   }

   private static VoxelShape rotated(float[] b, Direction facing) {
      double x1 = (double)b[0];
      double y1 = (double)b[1];
      double z1 = (double)b[2];
      double x2 = (double)b[3];
      double y2 = (double)b[4];
      double z2 = (double)b[5];
      byte var10000;
      switch (facing) {
         case EAST:
            var10000 = 1;
            break;
         case SOUTH:
            var10000 = 2;
            break;
         case WEST:
            var10000 = 3;
            break;
         default:
            var10000 = 0;
      }

      int turns = var10000;

      for(int i = 0; i < turns; ++i) {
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
