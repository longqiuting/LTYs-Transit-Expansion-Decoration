// 通用装饰：平面镜子方块（mtrlte:mirror）—— 六向朝向（四面墙 + 天花板/地面），按相邻镜面自动连接四边。
package dev.js.mtrheadlight.decor;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;
import net.minecraft.world.WorldView;

/**
 * 平面镜子：FACING = 镜面正面（反射面）的法线，六向都支持：
 * 点击墙的四个侧面 → 贴在墙上（水平四向）；点击地面顶面 → facing=up（镜片贴地面、正面朝上）；
 * 点击天花板底面 → facing=down（镜片贴天花板、正面朝下）。
 *
 * <p>碰撞/轮廓是与模型一致的 1/16 格薄片，贴在方块背向 FACING 的那个面上：
 * up → y 0..1；down → y 15..16；south → z 0..1；north → z 15..16；east → x 0..1；west → x 15..16。
 *
 * <p>LEFT/RIGHT/TOP/BOTTOM 表示四条边框是否与相邻镜子连接（连接时省略该边框贴图）。四个方向按
 * blockstates/mirror.json 的模型旋转换算到世界方向（模型局部轴：-X=左、+X=右、+Y=上、-Y=下、
 * +Z=正面；1.20.1 的 variant x/y 旋转 = R_y(-y)·R_x(-x)）：
 * <ul>
 *   <li>south(y=0)：left=west, right=east, top=up, bottom=down</li>
 *   <li>west(y=90)：left=north, right=south, top=up, bottom=down</li>
 *   <li>north(y=180)：left=east, right=west, top=up, bottom=down</li>
 *   <li>east(y=270)：left=south, right=north, top=up, bottom=down</li>
 *   <li>up(x=90)：left=west, right=east, top=north, bottom=south</li>
 *   <li>down(x=270)：left=west, right=east, top=south, bottom=north</li>
 * </ul>
 */
public class MirrorBlock extends Block {

    public static final DirectionProperty FACING = Properties.FACING;
    public static final BooleanProperty LEFT = BooleanProperty.of("left");
    public static final BooleanProperty RIGHT = BooleanProperty.of("right");
    public static final BooleanProperty TOP = BooleanProperty.of("top");
    public static final BooleanProperty BOTTOM = BooleanProperty.of("bottom");

    private static final VoxelShape SOUTH_SHAPE = Block.createCuboidShape(0, 0, 0, 16, 16, 1);
    private static final VoxelShape WEST_SHAPE = Block.createCuboidShape(15, 0, 0, 16, 16, 16);
    private static final VoxelShape NORTH_SHAPE = Block.createCuboidShape(0, 0, 15, 16, 16, 16);
    private static final VoxelShape EAST_SHAPE = Block.createCuboidShape(0, 0, 0, 1, 16, 16);
    private static final VoxelShape UP_SHAPE = Block.createCuboidShape(0, 0, 0, 16, 1, 16);
    private static final VoxelShape DOWN_SHAPE = Block.createCuboidShape(0, 15, 0, 16, 16, 16);

    public MirrorBlock(final AbstractBlock.Settings settings) {
        super(settings);
        setDefaultState(getStateManager().getDefaultState()
                .with(FACING, Direction.SOUTH)
                .with(LEFT, false).with(RIGHT, false).with(TOP, false).with(BOTTOM, false));
    }

    @Override
    protected void appendProperties(final StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, LEFT, RIGHT, TOP, BOTTOM);
    }

    /** 模型局部 -X 边框（模型里的左框，left=true 时省略）在世界中的方向。 */
    private static Direction leftOf(final Direction facing) {
        return switch (facing) {
            case SOUTH -> Direction.WEST;
            case WEST -> Direction.NORTH;
            case NORTH -> Direction.EAST;
            case EAST -> Direction.SOUTH;
            case UP -> Direction.WEST;
            case DOWN -> Direction.WEST;
        };
    }

    private static Direction rightOf(final Direction facing) {
        return leftOf(facing).getOpposite();
    }

    /** 模型局部 +Y 边框（模型里的上框）在世界中的方向。 */
    private static Direction topOf(final Direction facing) {
        return switch (facing) {
            case UP -> Direction.NORTH;
            case DOWN -> Direction.SOUTH;
            default -> Direction.UP;
        };
    }

    private static Direction bottomOf(final Direction facing) {
        return topOf(facing).getOpposite();
    }

    public static BlockState updateConnections(final BlockState state, final BlockView world, final BlockPos pos) {
        final Direction facing = state.get(FACING);
        final boolean left = connects(world, pos, facing, leftOf(facing));
        final boolean right = connects(world, pos, facing, rightOf(facing));
        final boolean top = connects(world, pos, facing, topOf(facing));
        final boolean bottom = connects(world, pos, facing, bottomOf(facing));
        return state.with(LEFT, left).with(RIGHT, right).with(TOP, top).with(BOTTOM, bottom);
    }

    /**
     * 本块沿 in-plane 方向 {@code edge} 的那条边框是否与相邻镜子相连（相连则省略边框贴图）。
     *
     * <p>判据来自薄片几何（薄片贴在方块背向 FACING 的那个面上）：
     * <ol>
     *   <li><b>同平面</b>：{@code pos + edge} 处是同 FACING 的镜子 —— 两面共面相邻，镜墙/镜地面/镜天花板连续；</li>
     *   <li><b>邻块正面朝向本块</b>：{@code pos + edge} 处镜子的 FACING == edge —— 它的镜片贴在两格交界面
     *       （背对本块这一边），从本块这条边接出去，与本镜面成 90°（例：朝南的镜子 + 东侧朝东的镜子；
     *       地面朝上的镜子 + 北侧朝北的镜子）；</li>
     *   <li><b>背面相邻的垂直镜</b>：本块背面 {@code pos - facing} 处镜子的 FACING == -edge —— 它的镜片
     *       沿本块背面铺开，恰好与本块这条边框在同一条棱上相接（例：朝下的天花板镜与南侧朝南的墙面镜
     *       在天花板/墙顶的墙角相接；朝西的镜子贴在本块北侧格子时与本块右边框相接）。</li>
     * </ol>
     *
     * 邻块在正面/背面仅相贴而镜面不在本块边框处相交（例如本块南向、东侧邻块朝西 —— 邻块镜片在它自己的
     * 东边、离本块这条边还有一整格）时不算连接，避免误删边框。
     */
    private static boolean connects(final BlockView world, final BlockPos pos, final Direction facing,
                                    final Direction edge) {
        final BlockState neighbor = world.getBlockState(pos.offset(edge));
        if (neighbor.getBlock() instanceof MirrorBlock) {
            final Direction g = neighbor.get(FACING);
            if (g == facing || g == edge) {
                return true;
            }
        }
        final BlockState behind = world.getBlockState(pos.offset(facing.getOpposite()));
        if (behind.getBlock() instanceof MirrorBlock && behind.get(FACING) == edge.getOpposite()) {
            return true;
        }
        // 三维墙角（立方体/柱子的棱角）：两块镜分别贴在同一个实心块的两个相邻面上，
        // 位于对角格 pos + edge - facing，第二块的正面朝向 edge；两条边框在这个棱上相接。
        final BlockState diagonal = world.getBlockState(pos.offset(edge).offset(facing.getOpposite()));
        return diagonal.getBlock() instanceof MirrorBlock && diagonal.get(FACING) == edge;
    }

    @Override
    public BlockState getPlacementState(final ItemPlacementContext ctx) {
        // 点哪个面就贴哪个面：正面朝点击面方向（点击地面顶面 → up；点击天花板底面 → down）。
        // 允许悬空放置，所以六个方向一律直接取点击面。
        final Direction facing = ctx.getSide();
        final BlockState state = getDefaultState().with(FACING, facing);
        return updateConnections(state, ctx.getWorld(), ctx.getBlockPos());
    }

    @Override
    public boolean canPlaceAt(final BlockState state, final WorldView world, final BlockPos pos) {
        return true; // 按用户要求允许悬空放置（不要求背后有实心方块支撑）
    }

    @Override
    public BlockState getStateForNeighborUpdate(final BlockState state, final Direction direction,
                                                final BlockState neighborState, final WorldAccess world,
                                                final BlockPos pos, final BlockPos neighborPos) {
        return updateConnections(state, world, pos);
    }

    @Override
    public void onBlockAdded(final BlockState state, final World world, final BlockPos pos,
                             final BlockState oldState, final boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        if (!world.isClient) {
            // 三维转角连接会看对角格（pos + edge - facing），所以要刷新 26 邻格内的所有镜子。
            updateNearbyMirrors(world, pos, this);
        }
    }

    @Override
    public void onStateReplaced(final BlockState state, final World world, final BlockPos pos,
                                final BlockState newState, final boolean moved) {
        super.onStateReplaced(state, world, pos, newState, moved);
        if (!world.isClient && !state.isOf(newState.getBlock())) {
            updateNearbyMirrors(world, pos, this);
        }
    }

    static void updateNearbyMirrors(final World world, final BlockPos pos, final Block source) {
        final BlockPos.Mutable np = new BlockPos.Mutable();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    np.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (world.getBlockState(np).getBlock() instanceof MirrorBlock) {
                        world.updateNeighbor(np, source, pos);
                    }
                }
            }
        }
    }

    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world, final BlockPos pos,
                                      final ShapeContext context) {
        return shapeOf(state);
    }

    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockView world, final BlockPos pos,
                                        final ShapeContext context) {
        return shapeOf(state);
    }

    private static VoxelShape shapeOf(final BlockState state) {
        return slabFor(state.get(FACING));
    }

    /** 单个镜面方向对应的 1/16 薄片碰撞箱（多面镜/平面镜共用）。 */
    static VoxelShape slabFor(final Direction facing) {
        return switch (facing) {
            case WEST -> WEST_SHAPE;
            case NORTH -> NORTH_SHAPE;
            case EAST -> EAST_SHAPE;
            case UP -> UP_SHAPE;
            case DOWN -> DOWN_SHAPE;
            default -> SOUTH_SHAPE;
        };
    }
}
