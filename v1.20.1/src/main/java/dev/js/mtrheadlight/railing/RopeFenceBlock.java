// 隔离栏（绳索柱）方块：8 档旋转（90°×4 + 45°×4，每档 45°）、右键两节点连绳索、拆除清反向链。
package dev.js.mtrheadlight.railing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.IntProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * 隔离栏（绳索柱）{@code mtrlte:rope_fence}。
 *
 * <h2>旋转：8 档，每档 45°</h2>
 * 方块只有一个整型属性 {@link #ROTATION}（0..7，角度 = rotation × 45°）：偶数档走完整模型 + blockstate
 * {@code y = rotation × 45}（0/90/180/270°；原版 blockstate 只支持 90° 步进），奇数档走空模型 + BER
 * （{@code RopeFenceRenderer} 用完整模型按任意 yaw = rotation × 45° 渲染）。放置时按玩家朝向取最近的一档：
 * {@code round(yaw / 45) mod 8}。
 *
 * <h2>碰撞 / 框选</h2>
 * <p>居中的小柱子盒子（宽 3/16 格、从地面到 1 格高），对 8 个状态一样（绕方块中心转不变）。
 * {@link #getCullingShape} 返回空集 + {@code nonOpaque()}：不是满方块，邻居朝我们的面不能被剔除。
 *
 * <h2>右键连绳索</h2>
 * <ol>
 *   <li>右键第一个节点：记下「某玩家（按维度）选中了这个坐标」，提示「已选中隔离栏节点 1」；</li>
 *   <li>再右键<b>另一个</b>节点：两边方块实体互存对方坐标（{@link RopeFenceBlockEntity#addLink}），
 *       渲染器在两者之间画一根拉伸的绳索。已经连过就不重加，只提示；</li>
 *   <li>右键同一节点：取消选择。</li>
 * </ol>
 * <p>绳索挂在哪两个连接块上由 {@link #shortestPair} 现算：A 的 4 个连接块（素材 {@code point} 组
 * 4..7：西 / 北 / 南 / 东）与 B 的 4 个连接块两两比世界坐标距离，取最短的那一对。两端各自用自己
 * 旋转状态算出的连接块中心就是绳索的两端（{@link #connectorPoint}）。
 *
 * <h2>潜行 + 左键解绑</h2>
 * <p>潜行左键节点进入解绑选择（{@link #handleUnbindClick}，由 {@code RopeFenceUnbindClientMixin} /
 * {@code RopeFenceUnbindServerMixin} 在 {@code ClientPlayerInteractionManager#attackBlock} 与
 * {@code ServerPlayerInteractionManager#processBlockBreakingAction} 拦下原版「开始挖掘」后调用，
 * 潜行点节点头时客户端本地不出挖掘进度、不发破坏，服务端直接取消并回方块状态）：
 * 第一次选中第一个节点，第二次点另一个有连接的节点即两端互删 {@code links} 并刷新分段方块 / 客户端；
 * 点同一个节点取消；两点没连接则提示没有连接。没潜行时原版挖掘照旧，节点仍可正常拆掉。
 *
 * <h2>拆除</h2>
 * <p>{@link #onStateReplaced} 里调 {@link RopeFenceBlockEntity#unlinkAll}：清掉对方 BE 里的反向链，
 * 对方下一次渲染就没有这根绳索了。
 *
 * <p>本类<b>不引用任何 {@code net.minecraft.client.*}</b>：服务端与客户端共用同一份方块 / 方块实体，
 * 渲染在 {@link RopeFenceRenderer}（只在客户端注册）。
 */
public class RopeFenceBlock extends Block implements BlockEntityProvider {

    /** 旋转档位 0..7（角度 = 值 × 45°），换 blockstate 模型与 {@code y} 旋转。 */
    public static final IntProperty ROTATION = IntProperty.of("rotation", 0, 7);

    /** 连接块中心的高度（模型空间 1/16 格）：素材连接块 y = 16.6..18，中心 17.3。 */
    public static final double CONNECTOR_Y = 17.3D;

    /** 连接块中心（模型空间 1/16 格，x / z）：0=西、1=北、2=南、3=东（素材 point 组 4..7）。

     * 4 个连接块都是 0.2×0.24 的小方块，中心分别为 (6.8,8) / (8,6.8) / (8,9.2) / (9.2,8)。 */
    private static final double[][] CONNECTOR_CENTERS = {
            {6.8D, 8.0D},
            {8.0D, 6.8D},
            {8.0D, 9.2D},
            {9.2D, 8.0D}
    };

    /** 框选线用的形状（保持原样：绳柱本体 1 格高）。 */
    private static final VoxelShape SHAPE = Block.createCuboidShape(6.5D, 0.0D, 6.5D, 9.5D, 16.0D, 9.5D);

    /** 碰撞用的形状：抬高到 1.5 格，玩家跳不过去（跳跃高度 1.25 格）。框选线仍用 {@link #SHAPE}。 */
    private static final VoxelShape COLLISION_SHAPE = Block.createCuboidShape(6.5D, 0.0D, 6.5D, 9.5D, 24.0D, 9.5D);

    /** 每个玩家（按 UUID）当前选中的节点 + 所在维度。 */
    private static final Map<UUID, Selection> SELECTED = new HashMap<>();

    /** 每个玩家（按 UUID）在「解绑模式」（潜行 + 左键）里选中的第一个节点 + 所在维度。 */
    private static final Map<UUID, Selection> UNBIND_SELECTED = new HashMap<>();

    /** 一次「选中」记录：哪个维度里的哪个节点。换维度后旧选择作废（当成新选择）。 */
    private record Selection(RegistryKey<World> dimension, BlockPos pos) {
    }

    public RopeFenceBlock() {
        super(AbstractBlock.Settings.create()
                .mapColor(MapColor.IRON_GRAY)
                .strength(1.0F)
                .sounds(BlockSoundGroup.METAL)
                .nonOpaque());
        setDefaultState(getDefaultState().with(ROTATION, 0));
    }

    // ------------------------------------------------------------------ 属性 / 放置

    @Override
    protected void appendProperties(final StateManager.Builder<Block, BlockState> builder) {
        builder.add(ROTATION);
    }

    /** 放置：按玩家朝向取最近的 45° 档（{@code round(yaw / 45) mod 8}）。 */
    @Override
    public BlockState getPlacementState(final ItemPlacementContext ctx) {
        final int rotation = Math.floorMod(Math.round(ctx.getPlayerYaw() / 45.0F), 8);
        return getDefaultState().with(ROTATION, rotation);
    }

    // ------------------------------------------------------------------ 形状

    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world, final BlockPos pos,
                                      final ShapeContext context) {
        return SHAPE;
    }

    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockView world, final BlockPos pos,
                                        final ShapeContext context) {
        return COLLISION_SHAPE;
    }

    /** 空集：不让邻居朝我们的面被剔除（柱子不是满方块）。 */
    @Override
    public VoxelShape getCullingShape(final BlockState state, final BlockView world, final BlockPos pos) {
        return VoxelShapes.empty();
    }

    // ------------------------------------------------------------------ 方块实体

    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new RopeFenceBlockEntity(pos, state == null ? getDefaultState() : state);
    }

    // ------------------------------------------------------------------ 右键：连接

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        if (world.isClient) {
            // 客户端只负责摆臂；选择和连接都由服务端权威处理，再同步给客户端。
            return ActionResult.SUCCESS;
        }
        if (player.isSneaking()) {
            // 潜行右键：不连接，打开「绳索自定义」面板（每玩家一份配置）。
            if (player instanceof ServerPlayerEntity serverPlayer) {
                RopeFenceNet.open(serverPlayer);
            }
            return ActionResult.SUCCESS;
        }
        final UUID id = player.getUuid();
        final RegistryKey<World> dimension = world.getRegistryKey();
        final Selection selected = SELECTED.get(id);

        // ① 右键同一个节点：取消选择。
        if (selected != null && selected.dimension().equals(dimension) && selected.pos().equals(pos)) {
            SELECTED.remove(id);
            player.sendMessage(Text.translatable("message.mtrlte.rope_fence.cancelled"), true);
            return ActionResult.SUCCESS;
        }

        // ② 已有同维度的有效选择，且这次点的是另一个节点：连接。
        if (selected != null && selected.dimension().equals(dimension)
                && world.getBlockState(selected.pos()).isOf(this)
                && world.getBlockEntity(selected.pos()) instanceof RopeFenceBlockEntity peer
                && world.getBlockEntity(pos) instanceof RopeFenceBlockEntity self) {
            SELECTED.remove(id);
            // 已经连接过：直接覆盖原连接（用当前配置快照），不提示已连接过。
            if (self.hasLink(selected.pos())) {
                self.removeLink(selected.pos());
                peer.removeLink(pos);
            }
            // 建连时取操作者当前配置的快照写进两端（之后改玩家配置不影响这条已连好的绳索）。
            final RopeConfig snapshot = player instanceof ServerPlayerEntity serverPlayer
                    ? RopeConfigState.get(serverPlayer.getServer()).get(serverPlayer.getUuid())
                    : new RopeConfig();
            self.addLink(selected.pos(), snapshot);
            peer.addLink(pos, snapshot);
            self.markLinksChanged();
            peer.markLinksChanged();
            player.sendMessage(Text.translatable("message.mtrlte.rope_fence.linked"), true);
            return ActionResult.SUCCESS;
        }

        // ③ 没有有效选择（或换维度 / 选中的节点已被拆）：选中当前节点。
        SELECTED.put(id, new Selection(dimension, pos.toImmutable()));
        player.sendMessage(Text.translatable("message.mtrlte.rope_fence.selected"), true);
        return ActionResult.SUCCESS;
    }

    // ------------------------------------------------------------------ 潜行 + 左键：解绑

    /**
     * 潜行 + 左键节点的两段式解绑（服务端权威；由 {@code RopeFenceUnbindClientMixin} /
     * {@code RopeFenceUnbindServerMixin} 在 {@code ClientPlayerInteractionManager#attackBlock} /
     * {@code ServerPlayerInteractionManager#processBlockBreakingAction} 拦住原版「开始挖掘」后调用）。
     *
     * <ol>
     *   <li>第一次点某个节点：记为解绑选择的第一个节点，提示「已选中要解绑的节点 1」；</li>
     *   <li>再点同一个节点：取消解绑选择；</li>
     *   <li>再点<b>另一个</b>节点且两者有连接：两端互相删掉 {@code links}、各自
     *       {@link RopeFenceBlockEntity#markLinksChanged()}（落盘 + 重算绳索碰撞 + 同步客户端 BE），
     *       提示「已解除绳索连接」；</li>
     *   <li>再点另一个节点但两者没连接：提示「这两个节点没有连接」，同样结束这次选择。</li>
     * </ol>
     * <p>不影响普通左键：没潜行时 {@code ServerPlayerInteractionManager} 走原版挖掘，节点照常可拆。
     */
    public static void handleUnbindClick(final ServerPlayerEntity player, final World world, final BlockPos pos) {
        if (player == null || world == null || pos == null) {
            return;
        }
        final UUID id = player.getUuid();
        final RegistryKey<World> dimension = world.getRegistryKey();
        final Selection selected = UNBIND_SELECTED.get(id);

        // ① 同一个节点再按一次：取消解绑选择。
        if (selected != null && selected.dimension().equals(dimension) && selected.pos().equals(pos)) {
            UNBIND_SELECTED.remove(id);
            player.sendMessage(Text.translatable("message.mtrlte.rope_fence.unbind_cancelled"), true);
            return;
        }

        // ② 已有同维度、仍然有效的第一个节点，且这次点的是另一个节点：尝试解绑。
        if (selected != null && selected.dimension().equals(dimension)
                && world.getBlockState(selected.pos()).getBlock() instanceof RopeFenceBlock
                && world.getBlockEntity(pos) instanceof RopeFenceBlockEntity self
                && world.getBlockEntity(selected.pos()) instanceof RopeFenceBlockEntity peer) {
            UNBIND_SELECTED.remove(id);
            if (!self.hasLink(selected.pos()) || !peer.hasLink(pos)) {
                player.sendMessage(Text.translatable("message.mtrlte.rope_fence.unbind_not_linked"), true);
                return;
            }
            self.removeLink(selected.pos());
            peer.removeLink(pos);
            self.markLinksChanged();
            peer.markLinksChanged();
            player.sendMessage(Text.translatable("message.mtrlte.rope_fence.unbind_done"), true);
            return;
        }

        // ③ 没有有效选择（或换维度 / 选中的节点已被拆）：选中当前节点作为要解绑的第一端。
        UNBIND_SELECTED.put(id, new Selection(dimension, pos.toImmutable()));
        player.sendMessage(Text.translatable("message.mtrlte.rope_fence.unbind_selected"), true);
    }

    // ------------------------------------------------------------------ 拆除清理

    @Override
    public void onStateReplaced(final BlockState state, final World world, final BlockPos pos,
                                final BlockState newState, final boolean moved) {
        // 只在方块真的被换成别的东西时清理。此时本格 BE 还在（WorldChunk 先调
        // onStateReplaced 再 removeBlockEntity），所以 world.getBlockEntity(pos) 拿得到自己。
        if (!state.isOf(newState.getBlock())) {
            // 服务端：登记移除这个节点参与的所有绳索分段方块（tick 里再清，避免在方块替换里嵌套改世界）。
            if (!world.isClient) {
                RopeSegmentManager.onNodeRemoved(world, pos);
                if (world.getBlockEntity(pos) instanceof RopeFenceBlockEntity self) {
                    self.unlinkAll(world);
                }
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    // ------------------------------------------------------------------ 连接块坐标（服务端选对 + 客户端画绳索共用）

    /** 状态里的旋转档位（0..7）；状态里没有这个属性时兜底成 0。 */
    public static int rotationOf(final BlockState state) {
        return state.contains(ROTATION) ? state.get(ROTATION) : 0;
    }

    /**
     * 某个旋转状态下第 {@code index} 个连接块（0=西 / 1=北 / 2=南 / 3=东）的世界坐标（方块绝对坐标，单位格）。
     *
     * <p>模型空间连接块中心绕方块中心 (8,8) 转 rotation × 45°，方向和原版模型变换一致：
     * 每 45° 一步 {@code (dx, dz) → (dx·cosA − dz·sinA, dx·sinA + dz·cosA)}（A = rotation × 45°，
     * 与 blockstate {@code y} 的 90° 步进 {@code (x,z) → (16−z, x)} 在 A = 90° 时一致）。
     * y 不随旋转变：连接块中心 = pos.y + 17.3/16。
     */
    public static Vec3d connectorPoint(final BlockPos pos, final int rotation, final int index) {
        final double[] center = CONNECTOR_CENTERS[index & 3];
        final double dx = center[0] - 8.0D;
        final double dz = center[1] - 8.0D;
        final double angle = Math.toRadians((rotation & 7) * 45.0D);
        final double cos = Math.cos(angle);
        final double sin = Math.sin(angle);
        final double rx = dx * cos - dz * sin;
        final double rz = dx * sin + dz * cos;
        return new Vec3d(pos.getX() + (8.0D + rx) / 16.0D,
                pos.getY() + CONNECTOR_Y / 16.0D,
                pos.getZ() + (8.0D + rz) / 16.0D);
    }

    /**
     * 两个节点的 4×4 个连接块里，世界坐标距离最短的那一对。
     *
     * @return {@code [A 的连接块下标, B 的连接块下标]}
     */
    public static int[] shortestPair(final BlockPos a, final int rotationA,
                                     final BlockPos b, final int rotationB) {
        int bestA = 0;
        int bestB = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            final Vec3d pa = connectorPoint(a, rotationA, i);
            for (int j = 0; j < 4; j++) {
                final double distance = pa.squaredDistanceTo(connectorPoint(b, rotationB, j));
                if (distance < best) {
                    best = distance;
                    bestA = i;
                    bestB = j;
                }
            }
        }
        return new int[]{bestA, bestB};
    }
}
