package dev.js.mtrheadlight.railing;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class RopeSegmentBlock extends Block implements EntityBlock {
   public RopeSegmentBlock() {
      super(Properties.of().mapColor(MapColor.NONE).strength(-1.0F, 3600000.0F).sound(SoundType.METAL).noLootTable().noParticlesOnBreak().noOcclusion().pushReaction(PushReaction.BLOCK).isSuffocating((state, world, pos) -> false).isViewBlocking((state, world, pos) -> false));
   }

   private static VoxelShape collisionAt(BlockGetter world, BlockPos pos) {
      if (world != null && pos != null) {
         BlockEntity var3 = world.getBlockEntity(pos);
         if (var3 instanceof RopeSegmentBlockEntity) {
            RopeSegmentBlockEntity be = (RopeSegmentBlockEntity)var3;
            return be.collisionShape();
         }
      }

      return Shapes.empty();
   }

   private static VoxelShape shapeAt(BlockGetter world, BlockPos pos) {
      if (world != null && pos != null) {
         BlockEntity var3 = world.getBlockEntity(pos);
         if (var3 instanceof RopeSegmentBlockEntity) {
            RopeSegmentBlockEntity be = (RopeSegmentBlockEntity)var3;
            return be.shape();
         }
      }

      return Shapes.empty();
   }

   public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return collisionAt(world, pos);
   }

   public VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
      return shapeAt(world, pos);
   }

   public VoxelShape getOcclusionShape(BlockState state, BlockGetter world, BlockPos pos) {
      return Shapes.empty();
   }

   public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
      return new RopeSegmentBlockEntity(pos, state == null ? this.defaultBlockState() : state);
   }
}
