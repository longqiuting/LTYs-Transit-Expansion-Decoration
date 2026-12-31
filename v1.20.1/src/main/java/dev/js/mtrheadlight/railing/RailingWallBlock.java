package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.decor.RailHeight;

import java.util.Arrays;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/** Fixed wall/glass sections. The unrotated model is mounted against the west edge. */
public class RailingWallBlock extends Block {

    /** 扶手贴在哪一侧。 */
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;

    private final VoxelShape[] barriers = new VoxelShape[4];
    private final VoxelShape[] shapes = new VoxelShape[4];

    /**
     * @param settings   方块属性
     * @param modelBoxes 该段的粗包围盒，每项 {@code {x1, y1, z1, x2, y2, z2}}（模型空间坐标，单位 1/16 格）
     */
    public RailingWallBlock(AbstractBlock.Settings settings, double[][] modelBoxes) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(RailHeight.LOW,false).with(RailHeight.AUTO,false));
        final double[][] floorBoxes = stretchToFloor(modelBoxes);
        final double[][] guard = stretchToFloor(modelBoxes);
        // 24/16 above the walking surface. Freestanding slope sections rise a full block.
        for (var box : guard) box[4] = box[4] >= 30 ? 40 : 24;
        for (final Direction face : Direction.Type.HORIZONTAL) {
            barriers[face.getHorizontal()] = rotate(guard, face);
            shapes[face.getHorizontal()] = rotate(floorBoxes, face);
        }
    }

    /**
     * 框选用：把每个盒子的底面压到 {@code y=0}，顶面保持几何顶部 —— 参考模组的「一整条从地到顶的贴墙薄片」。
     *
     * <p>两个作用：① 本方块格子的下半部分也属于形状体，射线只要往下扫一点就会进格命中（几何悬在
     * {@code y≈14..31} 时，光靠贴着几何那一层的盒子会「隔着格子选不上」）；
     * ② 碰撞也从地面起，栏杆才是「挡人的一段」而不是「胸口一片悬空的薄片」。
     */
    private static double[][] stretchToFloor(double[][] boxes) {
        final double[][] out = new double[boxes.length][];
        for (int i = 0; i < boxes.length; i++) {
            final double[] b = boxes[i];
            out[i] = new double[]{b[0], 0, b[2], b[3], b[4], b[5]};
        }
        return out;
    }

    /** 把模型空间（贴墙侧在西、走向沿 z）的一组包围盒转到 {@code facing} 对应的世界空间。 */
    protected static VoxelShape rotate(double[][] boxes, Direction facing) {
        final VoxelShape[] parts = new VoxelShape[boxes.length];
        for (int i = 0; i < boxes.length; i++) {
            final double[] b = boxes[i];
            final double x1 = b[0], y1 = b[1], z1 = b[2];
            final double x2 = b[3], y2 = b[4], z2 = b[5];
            parts[i] = switch (facing) {
                // y=90：模型 +z → 世界 -x，模型 +x → 世界 +z（贴北侧，z=0..3）
                case NORTH -> Block.createCuboidShape(16 - z2, y1, x1, 16 - z1, y2, x2);
                // y=180：模型 +x → 世界 -x，模型 +z → 世界 -z（贴东侧，x=13..16）
                case EAST -> Block.createCuboidShape(16 - x2, y1, 16 - z2, 16 - x1, y2, 16 - z1);
                // y=270：模型 +z → 世界 +x，模型 +x → 世界 -z（贴南侧，z=13..16）
                case SOUTH -> Block.createCuboidShape(z1, y1, 16 - x2, z2, y2, 16 - x1);
                // y=0：原样（贴西侧）
                default -> Block.createCuboidShape(x1, y1, z1, x2, y2, z2);
            };
        }
        return parts.length == 1
                ? parts[0]
                : VoxelShapes.union(parts[0], Arrays.copyOfRange(parts, 1, parts.length));
    }

    // ------------------------------------------------------------------ 方块行为

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING,RailHeight.LOW,RailHeight.AUTO);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        var key=net.minecraft.registry.Registries.BLOCK.getId(this).getPath();
        if(key.contains("_corner")){
            var look=ctx.getHorizontalPlayerFacing();boolean outer=key.contains("corner_2"),mirror=key.endsWith("mirror");
            Direction edge=outer?(mirror?look:look.rotateYCounterclockwise()):(mirror?look.rotateYClockwise():look.getOpposite());
            return RailHeight.place(getDefaultState().with(FACING,edge),ctx);
        }
        final Direction side = ctx.getSide();
        // 点侧面 = 想贴那面墙，扶手贴在对侧；点顶面 / 底面 = 取玩家朝向（身前那一侧）。
        final Direction facing = side.getAxis().isHorizontal()
                ? side.getOpposite()
                : ctx.getHorizontalPlayerFacing();
        return RailHeight.place(getDefaultState().with(FACING, facing),ctx);
    }

    // ------------------------------------------------------------------ 形状

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return RailHeight.shape(state,shapes[state.get(FACING).getHorizontal()]);
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return RailHeight.shape(state,barriers[state.get(FACING).getHorizontal()]);
    }
    @Override public BlockState getStateForNeighborUpdate(BlockState s, Direction dir, BlockState next,
            net.minecraft.world.WorldAccess world, BlockPos pos, BlockPos near) {
        return dir==Direction.DOWN && s.contains(RailHeight.LOW)?s.with(RailHeight.LOW,RailHeight.bottom(next)):s;
    }
}
