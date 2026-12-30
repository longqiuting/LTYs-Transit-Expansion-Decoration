// 厦门 / BRT 闸机的方块本体：直接继承 MTR 的 BlockTicketBarrier，只把音效换成南滨的。
package dev.js.mtrheadlight.xiamen.ticket;

import dev.js.mtrheadlight.machine.FangsuFares;
import mtr.block.BlockTicketBarrier;
import mtr.block.IBlock;
import mtr.data.TicketSystem;
import mtr.mappings.Utilities;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.text.Text;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * 一款闸机的方块：{@code BlockTicketBarrier} 的子类，进站 / 出站各一个实例。
 *
 * <h2>为什么不自己写一套闸机</h2>
 * <p>MTR 的 {@code BlockTicketBarrier} 已经带齐了闸机需要的全部东西：
 * <ul>
 *   <li>{@code OPEN} 属性（{@code TicketSystem.EnumTicketBarrierOpen}：{@code closed / open /
 *       open_concessionary} 三值）—— 模型开合就挂在这个属性上；</li>
 *   <li>{@code onEntityCollision}：玩家穿过时调 {@code TicketSystem.passThrough}，判定、扣费、
 *       记分板（{@code mtr_balance} / {@code mtr_entry_zone}）、音效全在里面；</li>
 *   <li>{@code tick} + {@code Utilities.scheduleBlockTick}：开门 40 tick 后自动关门；</li>
 *   <li>{@code getOutlineShape} / {@code getCollisionShape}：柜体（本地 x 12..16、高 24）+
 *       关着时挡住通道的那道 2/16 薄墙（本地 z 7..9）；</li>
 *   <li>{@code getPlacementState}：放下时按玩家朝向定 {@code facing}，{@code open=closed}。</li>
 * </ul>
 * 天津地铁的闸机也是这么做的（{@code extends BlockTicketBarrier}），所以这是 MTR 生态的既定做法。
 *
 * <h2>为什么必须重写 {@code onEntityCollision}</h2>
 * <p>音效是<b>作为参数</b>传进 {@code passThrough} 的（5 个 {@code SoundEvent}），而 MTR 的
 * {@code BlockTicketBarrier} 在字节码里把 {@code mtr.SoundEvents.TICKET_BARRIER} /
 * {@code TICKET_BARRIER_CONCESSIONARY} 写死了 —— 没有可覆盖的钩子，所以只能照抄那 40 行
 * 判定逻辑、把音效换成我们自己的。判定逻辑对齐 MTR 的公开行为：
 *
 * <pre>
 *   if (world.isClient || !(entity instanceof PlayerEntity)) return;
 *   facing = state.get(FACING);
 *   local  = entity.getPos().subtract(pos.x+0.5, 0, pos.z+0.5).rotateY(radians(facing.asRotation()));
 *   if (open.isOpen())  { if (local.z &gt; 0) 关门; return; }      // 玩家已经穿过，收杆
 *   if (local.z &gt;= 0) return;                                   // 只认从「入口侧」走进来的
 *   result = TicketSystem.passThrough(world, pos, player, isEntrance, !isEntrance, 5 个音效, false);
 *   setBlockState(OPEN = result);
 *   if (result != CLOSED &amp;&amp; !已经排了 tick) scheduleBlockTick(this, 40);
 * </pre>
 *
 * <p><b>不需要任何 mixin</b>：{@code passThrough} 是现成的 {@code public static}，天津地铁打在上面的
 * 换乘逻辑照样生效（装了天津就自动支持换乘计时）。方速的闸机是另一套实现，与这边互不干扰。
 *
 * <h2>进出站的区别只有一处</h2>
 * <p>{@code isEntrance} → {@code passThrough(..., isEntrance = true, isExit = false, ...)}：
 * 进站走 {@code onEnter}（扣费、记入口区），出站走 {@code onExit}（清入口区、按里程扣）。模型、
 * 贴图、方块实体全一样 —— 两个方块用同一套模型（{@code rawmodels/ticket_barrier_*}）。
 *
 * <h2>几何从哪来</h2>
 * <p>方块本身只剩一份空模型（{@code mtrlte:block/empty}），几何由 {@link XiamenTicketGateRenderer}
 * 在运行时按 {@code assets/mtrlte/rawmodels/*.json}（Blockbench 原样导出）逐元素画 ——
 * 素材里的任意旋转角（{@code -11.5 / 3.25 / 44 …}）和三轴旋转原版模型格式都表达不了。
 *
 * <h2>本体 + 侧壳（JCM 式两格闸机）</h2>
 * <p>新素材的闸机是「两个柜子夹一条通道」：本体这份 JSON 里柜体在本地 {@code x 12..16}、挡杆一路扫到
 * {@code x -4}，而 {@code *_barrier_side.json} 是<b>同一坐标系</b>里镜像出来的另一个柜体
 * （本地 {@code x -4..0}）—— 也就是「本体旁边那一格」里的柜子。侧壳是<b>独立方块 + 独立物品</b>
 * （{@link XiamenTicketGates.Side}，地铁 / BRT 各一款，四台本体共用，不分进 / 出），玩家自己摆在
 * 通道另一侧（几何上的那一侧见 {@link #sideOf(Direction)}）。
 *
 * <p>碰撞<b>完全照 JCM 的 {@code TicketBarrier1}</b>：柜体 {@code y 0..24} + 关门时挡杆那面墙
 * {@code x 0..16 / z 7..9 / y 0..24}，1.5 格高 —— 玩家跳不过去（见 {@link #getCollisionShape}）。
 */
public class XiamenTicketGate extends BlockTicketBarrier implements BlockEntityProvider {

    /** 进站（{@code true}）还是出站。{@code BlockTicketBarrier} 把它存成了私有字段，这里自己留一份。 */
    private final boolean entrance;

    /** 用哪一套原始模型（{@code ticket_barrier} = 厦门地铁，{@code brt_barrier} = 厦门BRT）。 */
    private final String rawModel;

    public XiamenTicketGate(final boolean isEntrance, final String rawModel) {
        super(isEntrance);
        this.entrance = isEntrance;
        this.rawModel = rawModel;
    }

    /**
     * 另一只柜子（侧壳）在本体的哪一侧：素材里侧壳摆在本地 <b>x 为负</b> 的一侧，
     * 也就是 {@code FACING} 的逆时针邻居（北→西、东→北、南→东、西→南）。
     *
     * <p>推导：渲染器把模型转给世界的映射是 {@code y = FACING.getOpposite().asRotation()}
     * （原版 {@code "y"} 语义，见 {@link XiamenTicketGateRenderer}），而原版 {@code "y": n} 等价于
     * 「绕 Y 顺时针转 n/90 次」，本地 {@code -x}（西）跟着转 n/90 次就是 {@link Direction#rotateYCounterclockwise()}。
     *
     * <p>侧壳是<b>独立方块、玩家自己摆</b>（见 {@link XiamenTicketGates.Side}），所以这里只是给
     * 「通道两侧各一只柜子」这个摆法做几何说明，不再有代码替玩家放下侧壳。
     */
    public static Direction sideOf(final Direction facing) {
        return facing.rotateYCounterclockwise();
    }

    /** 进站闸机？ */
    public boolean entrance() {
        return this.entrance;
    }

    /** {@code ticket_barrier} / {@code brt_barrier}：{@link XiamenTicketGateRenderer} 拼 {@code _open / _closed} 用。 */
    public String rawModel() {
        return this.rawModel;
    }

    // ------------------------------------------------------------------ 放置

    /**
     * 放置：{@code facing} = <b>玩家水平朝向</b>（<b>不取反</b>，与 MTR 的 {@code BlockTicketBarrier} 一致），
     * {@code open = closed}。位置就是 {@code ctx.getBlockPos()}（你点的那面方块的相邻格），不搜附近空格。
     *
     * <h2>为什么这一块<b>不</b>用 {@code getHorizontalPlayerFacing().getOpposite()}</h2>
     * <p>闸机的 {@code facing} 根本不是「牌面法线」，而是<b>通行方向</b>：
     * {@link #onEntityCollision} 里那句 {@code if (along >= 0) return} 只认从<b>local −Z 侧</b>
     * （= {@code facing.getOpposite()} 那侧）走进来的人，而 MTR 的约定就是「放置者站在入口侧」。
     * {@code facing = 玩家朝向} 时，放下那一刻你正好站在 local −Z，抬脚就能刷卡过去；
     * 取 180° 会把入口侧翻到背后（闸机对放置者不响应），侧壳 {@code sideOf(facing)} 的摆法也会跟着翻。
     * 所以这里保留 MTR 的写法 —— 它和其它「贴面 + 面朝玩家」的方块不是同一个语义，是<b>有意的例外</b>。
     */
    @Override
    public BlockState getPlacementState(final net.minecraft.item.ItemPlacementContext ctx) {
        return getDefaultState()
                .with(FACING, ctx.getHorizontalPlayerFacing())
                .with(OPEN, TicketSystem.EnumTicketBarrierOpen.CLOSED);
    }

    // ------------------------------------------------------------------ 碰撞 / 框选

    /** 碰撞盒的高度：**1.5 格**，照 MTR {@code BlockTicketBarrier} / JCM {@code TicketBarrier1} 的 {@code 24}
     *  （本站之前误写成 16 = 1 格，玩家一跳就过）。 */
    private static final double COLLISION_TOP = 24.0D;

    /** Keep the four-unit shell and the Joban-sized overhang clear of the neighbouring lane. */
    @Override
    public VoxelShape getOutlineShape(final BlockState state, final BlockView world, final BlockPos pos,
                                      final ShapeContext context) {
        return IBlock.getVoxelShapeByDirection(12.0D, 0.0D, -4.1D, 16.0D, 18.0D, 20.1D, state.get(FACING));
    }

    /** The raised collision wall is present only while the reader is closed. */
    @Override
    public VoxelShape getCollisionShape(final BlockState state, final BlockView world, final BlockPos pos,
                                        final ShapeContext context) {
        final Direction facing = state.get(FACING);
        final VoxelShape frame = IBlock.getVoxelShapeByDirection(12.0D, 0.0D, -4.1D, 16.0D, COLLISION_TOP, 20.1D, facing);
        if (state.get(OPEN).isOpen()) {
            return frame;
        }
        // 挡杆那面墙：关门时封死整格（x 0..16、z 7..9），高度同 JCM 的 24 —— 跳不过去。
        return VoxelShapes.union(frame,
                IBlock.getVoxelShapeByDirection(0.0D, 0.0D, 7.0D, 16.0D, COLLISION_TOP, 9.0D, facing));
    }

    // ------------------------------------------------------------------ 放置 / 拆除（本体与侧壳互相独立）

    /**
     * 方块实体（纯锚点，见 {@link XiamenTicketGateBlockEntity}）。
     *
     * <p>几何由 {@link XiamenTicketGateRenderer} 在运行时按 rawmodels 里的 Blockbench 原始 JSON 画，
     * 不再有任何 blockstate 模型 —— 因为素材里的旋转角（-11.5 / 3.25 / 44 …）和三轴旋转
     * 原版模型格式表达不了。
     */
    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return XiamenTicketGateBlockEntity.create(pos, state);
    }

    @Override public <T extends BlockEntity> net.minecraft.block.entity.BlockEntityTicker<T> getTicker(
            World w,BlockState state,net.minecraft.block.entity.BlockEntityType<T> type) {
        if (w.isClient || type!=XiamenTicketGates.entityType()) return null;
        return (world,pos,s,entity)->{
            if (entity instanceof XiamenTicketGateBlockEntity gate) gate.syncPassage();
        };
    }

    private static boolean freePassage(World w,BlockPos p) {
        return w.getBlockEntity(p) instanceof XiamenTicketGateBlockEntity gate && gate.syncPassage();
    }

    @Override public void tick(BlockState state,net.minecraft.server.world.ServerWorld w,BlockPos pos) {
        if (!freePassage(w,pos)) super.tick(state,w,pos);
    }

    // Positive past the barrier, negative on the reader side. Cardinal directions need no rotation.
    private static double alongLane(BlockState state, BlockPos pos, PlayerEntity player) {
        Direction facing = state.get(FACING);
        return (player.getX() - pos.getX() - .5) * facing.getOffsetX()
                + (player.getZ() - pos.getZ() - .5) * facing.getOffsetZ();
    }

    @Override public void onPlaced(World w,BlockPos p,BlockState state,net.minecraft.entity.LivingEntity placer,
                                   net.minecraft.item.ItemStack stack) {
        super.onPlaced(w,p,state,placer,stack);
        XiamenTicketGateBlockEntity.restore(w,p,placer,stack);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                              Hand hand, BlockHitResult hit) {
        if (player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get())) {
            return XiamenTicketGateBlockEntity.configure(world,pos,player);
        }
        if (hand != Hand.MAIN_HAND || !FangsuFares.holdsTicket(player)) return ActionResult.PASS;
        if (world.isClient) return ActionResult.SUCCESS;
        if (player.isSpectator() || !player.isAlive() || freePassage(world,pos) || state.get(OPEN).isOpen()) return ActionResult.CONSUME;
        if (alongLane(state, pos, player) >= 0) {
            player.sendMessage(Text.translatable("fare.mtrlte.reader_side"), true);
        } else {
            scanTicket(state, world, pos, player);
        }
        return ActionResult.CONSUME;
    }

    // Both the reader and the collision trigger share the server's cooldown. A rejection stays closed.
    private void scanTicket(BlockState state, World world, BlockPos pos, PlayerEntity player) {
        var item = player.getMainHandStack().getItem();
        var cooldown = player.getItemCooldownManager();
        if (cooldown.isCoolingDown(item)) return;
        cooldown.set(item, 10);
        FangsuFares.pass(world, pos, player, entrance, () -> {
            var current=world.getBlockState(pos);
            if (!current.isOf(this) || current.get(OPEN).isOpen() || current.get(FACING)!=state.get(FACING)) return;
            world.setBlockState(pos, current.with(OPEN, TicketSystem.EnumTicketBarrierOpen.OPEN));
            if (!world.getBlockTickScheduler().isQueued(pos, this)) Utilities.scheduleBlockTick(world, pos, this, 40);
            world.playSound(null, pos, XiamenTicketGateSounds.CRT_TICKET,
                    net.minecraft.sound.SoundCategory.BLOCKS, 0.7F, 1.0F);
        });
    }

    @Override
    public void onEntityCollision(final BlockState state, final World world, final BlockPos pos,
                                  final Entity entity) {
        if (world.isClient || !(entity instanceof PlayerEntity player) || player.isSpectator() || !player.isAlive()) return;
        // Check the server's policy before either ticket engine can see the player.
        if (freePassage(world,pos)) return;
        double along = alongLane(state, pos, player);
        if (state.get(OPEN).isOpen()) {
            if (along > 0) world.setBlockState(pos, state.with(OPEN, TicketSystem.EnumTicketBarrierOpen.CLOSED));
            return;
        }
        if (along >= 0) return;
        if (FangsuFares.holdsTicket(player)) {
            scanTicket(state, world, pos, player);
            return;
        }

        // 四个「成功」槽位（进 / 进·优惠 / 出 / 出·优惠）全用 crt_ticket，
        // 一个「失败」槽位用降调的 crt_ticket_error —— 见 XiamenTicketGateSounds。
        final TicketSystem.EnumTicketBarrierOpen result = TicketSystem.passThrough(world, pos, player,
                this.entrance, !this.entrance,
                XiamenTicketGateSounds.CRT_TICKET, XiamenTicketGateSounds.CRT_TICKET,
                XiamenTicketGateSounds.CRT_TICKET, XiamenTicketGateSounds.CRT_TICKET,
                XiamenTicketGateSounds.CRT_TICKET_ERROR, false);
        world.setBlockState(pos, state.with(OPEN, result));

        if (result != TicketSystem.EnumTicketBarrierOpen.CLOSED
                && !world.getBlockTickScheduler().isQueued(pos, this)) {
            // 40 tick（2 秒）后由继承来的 tick() 关门。
            Utilities.scheduleBlockTick(world, pos, this, 40);
        }
    }
}
