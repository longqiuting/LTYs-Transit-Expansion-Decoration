package dev.js.mtrheadlight.forge.probe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 编译期探针：证明 MTR 的 Forge 产物可以直接 {@code extends}，并且可以用官方法名覆写它的方法。
 *
 * <p>MTR 的 Forge 发布物是 Forge 生产命名：类名是 official（net.minecraft.world.level...），
 * 但继承来的 MC 方法还是 SRG（m_xxxxx_）。ForgeGradle 的开发期 classpath 是 official 方法名，
 * 两者在 reobf 之后映射到同一个 m_xxxxx_，所以这里写 {@code @Override getShape} 既能编译，
 * 运行时也真的覆写上。这个类不注册、不进注册表，只作为「依赖真的可用」的证据。
 */
public final class MtrCompileProbe extends mtr.block.BlockPSDAPGDoorBase {

    public MtrCompileProbe() {
        super();
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return super.getShape(state, level, pos, context);
    }

    /**
     * 这个才是 MTR 自己声明覆写过的那个方法：1.19.2 的 getCollisionShape = m_5939_，
     * 正是 {@code BlockPSDAPGDoorBase} 里看到的 m_5939_。reobf 之后本方法也变成 m_5939_，
     * 即真的覆写到了 MTR 的门碰撞箱。
     */
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return super.getCollisionShape(state, level, pos, context);
    }

    /**
     * 探针不落地实体（MTR 的方块实体需要它自己的注册表与 TE 类型），返回 null 即可：
     * 这里只验证「能继承、能覆写、能实现接口」三件事。
     */
    @Override
    public mtr.mappings.BlockEntityMapper createBlockEntity(BlockPos pos, BlockState state) {
        return null;
    }

    /** EntityBlock 的官方名入口（MTR 的 mapper 没有覆盖它，必须自己实现）。 */
    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return null;
    }
}
