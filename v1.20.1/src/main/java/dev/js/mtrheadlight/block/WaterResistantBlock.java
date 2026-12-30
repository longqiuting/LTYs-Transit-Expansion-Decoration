// 防水标记接口：让「碰撞箱不满格」的自定义方块不会被流水冲掉。
package dev.js.mtrheadlight.block;

import net.minecraft.block.BlockState;
import net.minecraft.block.FluidFillable;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldAccess;

/**
 * 「不许流水进来 / 不许被流水顶掉」的方块标记接口。
 *
 * <h2>为什么薄片 / 小盒子方块会被水冲掉</h2>
 * <p>原版判定「水能不能流进这一格」的入口是 {@code FlowableFluid#canFill}（1.20.1 字节码）：
 * <ol>
 *   <li>方块是 {@link FluidFillable} → 问它的 {@code canFillWithFluid(...)}；</li>
 *   <li>门 / 告示牌（{@code BlockTags.SIGNS}）/ 梯子 / 甘蔗 / 气泡柱 / 传送门 / 结构空位 → 不能进；</li>
 *   <li>其余一律 {@code !state.blocksMovement()} —— 而 {@code blocksMovement()} 就是 state 建好时
 *       缓存的 {@code solid} 标志（{@code AbstractBlockState#shouldBeSolid}）：</li>
 * </ul>
 * <pre>
 *   forceSolid → true；forceNotSolid → false；dynamicBounds（shapeCache == null）→ false；
 *   碰撞箱空 → false；碰撞箱包围盒「平均边长 ≥ 0.729」或「y 方向厚度 ≥ 1.0」→ true；否则 false。
 * </pre>
 * <p>于是凡是<b>碰撞箱不是整格、又没到 1 格高</b>的方块（挂墙 DEP 10/16 高、挂顶 DEP 斜牌框、
 * 挂杆碰撞为空、挂钟、出口指示牌、液体安检机、灯带、eye candy 小牌子、方速门上段……）都会被
 * 判成 {@code solid=false} → 水能「流进来」→ {@code FlowableFluid#flow} 先调
 * {@code beforeBreakingBlock}（{@code WaterFluid} 的实现就是 {@code Block.dropStacks}：把方块
 * 连同方块实体掉落物一起掉出来）再把这一格换成水。表现就是「方块被水冲走」。
 *
 * <h2>为什么用 {@link FluidFillable} 而不是 {@code Settings#solid()}</h2>
 * <ul>
 *   <li>{@code canFill} 的第 1 条分支直接问 {@link FluidFillable}；{@code FlowableFluid#flow} 里
 *       「是 FluidFillable 就只调 {@code tryFillWithFluid}（不调 {@code beforeBreakingBlock}、
 *       不换块）」—— 两个都返回 {@code false}，水既不会流进来，也不会触发掉落 / 替换；</li>
 *   <li>{@code Settings#solid()} 会把 {@code state.isSolid()} 整个改成 true，连带影响
 *       {@code blocksMovement()}、活塞 / 红石 / 刷怪 / 寻路等一堆与「防水」无关的判定；
 *       这里只改「水能不能进这一格」，不动任何其它玩法；</li>
 *   <li>方块本来就不是「装液体的容器」（不是含水方块）：{@code canFillWithFluid} 的语义就是
 *       「不能装流体」，返回 false 与 {@code LadderBlock} 这类原版方块被 {@code canFill} 排除
 *       是同一个效果。</li>
 * </ul>
 *
 * <h2>用法</h2>
 * <p>受影响方块（全是「碰撞箱不满格、非满高」的薄片 / 小件）的类声明后面加
 * {@code implements WaterResistantBlock} 即可，不需要改 Settings、碰撞箱或任何玩法逻辑。
 * 整格 / 满高（y 厚度 ≥ 1 格）的方块本来就是 solid，不受水影响，不用加。
 */
public interface WaterResistantBlock extends FluidFillable {

    /** 这一格不能装流体：水 / 岩浆都流不进来（{@code FlowableFluid#canFill} 第 1 条分支）。 */
    @Override
    default boolean canFillWithFluid(final BlockView world, final BlockPos pos, final BlockState state,
                                     final Fluid fluid) {
        return false;
    }

    /**
     * 万一 {@code FlowableFluid#flow} 被直接调到这一格：什么也不做、返回 false
     * （不触发 {@code beforeBreakingBlock} 掉落，也不把这格换成流体）。
     */
    @Override
    default boolean tryFillWithFluid(final WorldAccess world, final BlockPos pos, final BlockState state,
                                     final FluidState fluidState) {
        return false;
    }
}
