// 隔离栏绳索分段方块 mtrlte:rope_segment：不可见、无物品、无掉落、不进创造页签、不可破坏的
// 技术方块。每格一个，碰撞 / 框选形状直接读本格方块实体里缓存好的局部 VoxelShape。
// 语言名「隔离栏绳索」让 Jade 等显示名字而不是空气。
package dev.js.mtrheadlight.railing;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.piston.PistonBehavior;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;

/**
 * 隔离栏绳索的隐藏分段方块 {@code mtrlte:rope_segment}（照方速「曲线站台单元」：一格一个方块，
 * 形状读 BE）。由 {@link RopeSegmentManager} 在服务端沿绳索曲线放置 / 更新 / 清除。
 *
 * <ul>
 *   <li><b>不可见</b>：模型为空 elements；无方块实体渲染器；</li>
 *   <li><b>无物品 / 无掉落 / 不进创造页签 / 无标签</b>：不注册对应的 {@code BlockItem}，{@code dropsNothing()}；</li>
 *   <li><b>不可破坏</b>：硬度 -1（生存挖不动），并配合 {@code RopeFenceBlocks} 里注册的
 *       {@code PlayerBlockBreakEvents.BEFORE} 拦掉创造模式拆除与爆炸/活塞（{@code strength(-1, 3600000)} +
 *       {@code PistonBehavior.BLOCK}）；</li>
 *   <li><b>碰撞 / 框选</b>：{@link #getCollisionShape} / {@link #getOutlineShape} 返回 BE 里的同一份
 *       局部形状（照方速 {@code CellGeometry.outlineBoxes}：1/32 子格精确多边形裁切 + 二维贪心
 *       矩形合并）；方块 settings 照方速 {@code BlockCurvedPlatform}：{@code suffocates} 与
 *       {@code blockVision} 都恒为 false。</li>
 * </ul>
 */
public class RopeSegmentBlock extends Block implements BlockEntityProvider {

    public RopeSegmentBlock() {
        super(AbstractBlock.Settings.create()
                .mapColor(MapColor.CLEAR)
                .strength(-1.0F, 3600000.0F)
                .sounds(BlockSoundGroup.METAL)
                .dropsNothing()
                .noBlockBreakParticles()
                .nonOpaque()
                .pistonBehavior(PistonBehavior.BLOCK)
                // 方速 BlockCurvedPlatform：method_26243((s,w,p)->false) / method_26245((s,w,p)->false)
                .suffocates((state, world, pos) -> false)
                .blockVision((state, world, pos) -> false));
    }

    private static VoxelShape collisionAt(final BlockView world, final BlockPos pos) {
        if (world != null && pos != null && world.getBlockEntity(pos) instanceof RopeSegmentBlockEntity be) {
            return be.collisionShape();
        }
        return VoxelShapes.empty();
    }

    private static VoxelShape shapeAt(final BlockView world, final BlockPos pos) {
        if (world != null && pos != null && world.getBlockEntity(pos) instanceof RopeSegmentBlockEntity be) {
            return be.shape();
        }
        return VoxelShapes.empty();
    }

    // ------------------------------------------------------------------ 形状：全部读 BE

    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockView world, final BlockPos pos,
                                        final ShapeContext context) {
        return collisionAt(world, pos);
    }

    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world, final BlockPos pos,
                                      final ShapeContext context) {
        return shapeAt(world, pos);
    }

    /** 空集：不让邻居朝我们的面被剔除，也不做遮挡剔除。 */
    @Override
    public VoxelShape getCullingShape(final BlockState state, final BlockView world, final BlockPos pos) {
        return VoxelShapes.empty();
    }

    // ------------------------------------------------------------------ 方块实体

    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new RopeSegmentBlockEntity(pos, state == null ? getDefaultState() : state);
    }
}
