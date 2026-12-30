package dev.js.mtrheadlight.xiamen.pids;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;

/** Shenzhen and Fuzhou PIDS extension, centred above either half in all orientations. */
final class RegionalPole extends Block {
    private static final VoxelShape OUTLINE = Block.createCuboidShape(6, 0, 6, 10, 16, 10);
    private static final VoxelShape ROD = Block.createCuboidShape(7.5, 0, 7.5, 8.5, 16, 8.5);

    RegionalPole(Settings settings) {
        super(settings);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return OUTLINE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return ROD;
    }
}
