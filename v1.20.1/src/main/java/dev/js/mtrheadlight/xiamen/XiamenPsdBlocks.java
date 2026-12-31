// Xiamen PSD blocks — 直接继承 MTR 的方块 / 方块实体（不做移植副本）。
package dev.js.mtrheadlight.xiamen;

import java.util.function.Consumer;

import dev.js.mtrheadlight.block.WaterResistantBlock;
import mtr.block.BlockAPGDoor;
import mtr.block.BlockAPGGlass;
import mtr.block.BlockAPGGlassEnd;
import mtr.block.BlockPSDAPGDoorBase;
import mtr.block.BlockPSDAPGBase;
import mtr.block.BlockPSDAPGGlassBase;
import mtr.block.BlockPSDAPGGlassEndBase;
import mtr.block.BlockPSDTop;
import mtr.block.IBlock;
import mtr.mappings.BlockEntityMapper;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.Items;
import net.minecraft.state.property.Properties;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/**
 * 厦门屏蔽门的两套方块 —— <b>全部继承 MTR 的方块类</b>，只换贴图与名字。
 *
 * <p>全高 PSD：{@code Door / Glass / GlassEnd / Top}（2 高 + 吊板）；
 * 半高 APG：{@code ApgDoor / ApgGlass / ApgEnd}（2 高、无吊板，父类分别是 MTR 的
 * {@code BlockAPGDoor / BlockAPGGlass / BlockAPGGlassEnd}）。
 *
 * <h2>为什么必须继承（这是列车能自动开门的前提）</h2>
 * <p>MTR 的 {@code mtr.data.Train} 在扫描列车周围的方块时用的是
 * {@code instanceof mtr.block.BlockPSDAPGBase}，再交给
 * {@code TrainServer#openDoors(World, Block, BlockPos, int)}；后者又有两条硬判据：
 * <pre>
 *   1: aload_2
 *   1: instanceof  mtr/block/BlockPSDAPGDoorBase          // 方块必须是它的子类
 *  47: aload 8
 *  49: instanceof  mtr/block/BlockPSDAPGDoorBase
 *  55: aload 9
 *  57: instanceof  mtr/block/BlockPSDAPGDoorBase$TileEntityPSDAPGDoorBase   // 方块实体同理
 *  65: getstatic     BlockPSDAPGDoorBase.UNLOCKED        // 且 blockstate 的 unlocked 必须为 true
 * 105: invokevirtual TileEntityPSDAPGDoorBase.setOpen:(I)V  // 最后直接调 MTR 方块实体的 setOpen
 * </pre>
 * 所以「抄一份自己的类」永远不会被认出来：字节码里比较的是 MTR 自己的类型。
 * 天津地铁就是这么做的（{@code BlockPSDDoorTianjin extends BlockPSDAPGDoorBase}，
 * {@code TileEntityPSDDoorTianjin extends BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase}）。
 *
 * <h2>继承顺带拿到的东西</h2>
 * <ul>
 *   <li>{@code unlocked} 默认值 = {@code true}：原版 {@code StateManager#getDefaultState()} 返回
 *       {@code states.get(0)}，而 {@code BooleanProperty} 的候选顺序是 {@code true, false}
 *       （{@code ImmutableSet.of(true, false)}），所以 MTR 的屏蔽门「放下就是解锁的」——列车才会开；</li>
 *   <li>定时 tick 自动关门（{@code BlockPSDAPGDoorBase#tick}，由 {@code Utilities.scheduleBlockTick} 安排）、
 *       刷子锁定 / 解锁、上下段联动、碰撞随开合消失、{@code END} / {@code SIDE} 邻接推导；</li>
 *   <li>吊板 {@code BlockPSDTop}：{@code persistent} / {@code air_left} / {@code air_right} /
 *       {@code propagate_property} 全套逻辑，配合 MTR 的 {@code RenderPSDTop} 画线路图 / 站名。</li>
 * </ul>
 */
public final class XiamenPsdBlocks {

    private XiamenPsdBlocks() {
    }

    private static Item itemOrAir(Item item) {
        return item == null ? Items.AIR : item;
    }

    /**
     * 「这个方块属于哪条线路」—— 7 个方块类都实现它。
     *
     * <p>渲染器拿不到 BER 的注册信息（一个 {@code BlockEntityType} 覆盖五条线路的门），所以
     * 贴图变体只能从<b>方块实例</b>反查：{@code entity.getCachedState().getBlock() instanceof LineAware}。
     * 这样三项成本全为零：不做 map 查找、不额外分配、多条线路共用一个方块类。
     */
    public interface LineAware {

        /** 本方块所属线路。 */
        XiamenLine line();
    }

    /**
     * 把 MTR 屏蔽门的「临时态」关掉 —— 这是「门放下去就全透明」的根因所在。
     *
     * <p>MTR 3.2.x（1.18.2 / 1.19.2 / 1.19.4）的 {@code BlockPSDAPGDoorBase} 有一个
     * {@code TEMP = BooleanProperty.of("temp")} 属性并把它 add 进了 {@code appendProperties}
     * （javap 依据：{@code appendProperties} 里 add 了 END/FACING/HALF/SIDE/UNLOCKED/TEMP 六个）。
     * {@code BooleanProperty} 的候选是 {@code ImmutableSet.of(true, false)}，
     * {@code StateManager#getDefaultState()} 取 {@code states.get(0)}，所以<b>默认 TEMP=true</b>。
     * 而 {@code mtr.render.RenderPSDAPGDoor#render} 的头几行是：
     * <pre>
     *   0: getWorld()  … ifnull → return
     *  18: getstatic BlockPSDAPGDoorBase.TEMP
     *  25: IBlock.getStatePropertySafe(world, pos, TEMP)
     *  34: ifeq 38            // TEMP == false 才继续
     *  37: return             // TEMP == true → 直接不画
     * </pre>
     * 我们的 blockstate 是「只给粒子、无几何」的 {@code *_particle_only}，于是放下第一帧：
     * 模型空转 + BER 早退 = 整扇门全透明；列车开过一次门（{@code setOpen} 会把 TEMP 写成 false）
     * 或刷子动一下（状态刷新）之后才恢复。
     *
     * <p>修法就是让<b>默认态</b>直接是 TEMP=false，BER 从第一帧起就出画面。
     *
     * <p>为什么要 {@code contains} 判一下：MTR 3.6.x（1.20.1）里 {@code TEMP} 字段还在，
     * 但 {@code appendProperties} <b>没有</b>注册它（javap：只 add 了 END/FACING/HALF/SIDE/UNLOCKED
     * 五个），{@code RenderPSDAPGDoor} 也不再读它。对不含该属性的 state 调
     * {@code with(TEMP, ...)} 会抛 {@code IllegalArgumentException}，所以这里「有就改、没有就跳过」，
     * 四个版本可以共用同一份源码。
     */
    private static BlockState withoutTemp(final BlockState state) {
        return state.contains(BlockPSDAPGDoorBase.TEMP)
                ? state.with(BlockPSDAPGDoorBase.TEMP, false)
                : state;
    }

    /** 门扇（y+0 / y+1 两段，左右两扇对开）。 */
    public static final class Door extends BlockPSDAPGDoorBase implements LineAware {

        private final XiamenLine line;

        public Door(final XiamenLine line) {
            this.line = line;
            // 默认态就是 TEMP=false：放下的第一帧 RenderPSDAPGDoor 就出画面，不再「全透明」。
            setDefaultState(withoutTemp(getDefaultState()));
        }

        @Override
        public XiamenLine line() {
            return this.line;
        }

        /**
         * 放置状态再兜一层 TEMP。MTR 的 {@code BlockDirectionalDoubleBlockBase#getPlacementState}
         * 是用 {@code getAdditionalState(pos, facing)} 搭的，而它（javap）
         * {@code invokevirtual getDefaultState()} —— 所以上面改了默认态其实就够；
         * 这里显式再改一次，防止哪天默认态被别处（{@code getAdditionalState} 重写）绕开。
         *
         * <h2>朝向：父类的写法就是对的，不要再「修」</h2>
         * <p>父类 {@code BlockDirectionalDoubleBlockBase#getPlacementState} 的字节码是
         * {@code ItemPlacementContext.getHorizontalPlayerFacing()} → {@code FACING}
         * （<b>没有</b> {@code getOpposite()}，片段见 {@code FangsuPsdDoorBlock#getPlacementState}）。
         * {@code FACING} 的语义是「门扇贴的那条边」：{@code IBlock.getVoxelShapeByDirection(0,0,0,16,h,4,FACING)}
         * 在 {@code FACING=NORTH} 时是 {@code z 0..4}（北边）。所以玩家朝北放 → 门扇落在北边 =
         * 玩家对面那条边、正面朝北。<b>给这里加 {@code getOpposite()} 就会把门翻到玩家这一侧的内侧</b>
         * 厦门整套（门 / 玻璃 / 端部）都走 {@link PsdAPGItem}，那里也是
         * MTR 的 {@code ItemPSDAPGBase} 写法：{@code FACING = getHorizontalPlayerFacing()}。
         */
        @Override
        public BlockState getPlacementState(final ItemPlacementContext context) {
            final BlockState state = super.getPlacementState(context);
            return state == null ? null : withoutTemp(state);
        }

        @Override
        public BlockEntityMapper createBlockEntity(BlockPos pos, BlockState state) {
            return new TileEntityXiamenPSDDoor(pos, state);
        }

        @Override
        public Item asItem() {
            return itemOrAir(this == XiamenObjects.shenzhenLcd ? XiamenObjects.shenzhenLcdItem : XiamenObjects.set(this.line).doorItem);
        }
    }

    /** 门扇方块实体 —— MTR 的 {@code setOpen} / {@code getOpen} 就在这里，列车调的就是它。 */
    public static final class TileEntityXiamenPSDDoor extends BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase {

        // Both halves of the LCD sample the upper-left leaf.
        int lastLcdOpening = -1;
        boolean lcdClosing;

        public TileEntityXiamenPSDDoor(BlockPos pos, BlockState state) {
            super(XiamenObjects.psdDoorEntityType(), pos, state);
        }
    }

    /** 刷子连接同向的同款全高玻璃。上下两块使用相同的边框状态。 */
    public static class Glass extends BlockPSDAPGGlassBase implements LineAware {

        private final XiamenLine line;

        public Glass(final XiamenLine line) {
            this.line = line;
        }

        @Override
        public XiamenLine line() {
            return this.line;
        }

        @Override
        public Item asItem() {
            return itemOrAir(XiamenObjects.set(this.line).glassItem);
        }

        @Override
        public ActionResult onUse(BlockState state,World world,BlockPos pos,
                PlayerEntity player,Hand hand,
                BlockHitResult hit) {
            if (!player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get())) return ActionResult.PASS;
            return PanelPair.brush(world,pos.up(state.get(IBlock.HALF)==DoubleBlockHalf.UPPER?1:2),player,hit,false);
        }

        @Override public BlockState getStateForNeighborUpdate(BlockState s, Direction d, BlockState n,
                                                                WorldAccess w, BlockPos p, BlockPos near) {
            return PanelPair.afterRemoval(super.getStateForNeighborUpdate(s,d,n,w,p,near),d,n);
        }
    }

    /** 端部收口（{@code touching_left} / {@code touching_right}）。 */
    public static final class GlassEnd extends BlockPSDAPGGlassEndBase implements LineAware, net.minecraft.block.BlockEntityProvider {
        @Override
        protected void appendProperties(net.minecraft.state.StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder);
            builder.add(CornerGlass.OPEN);
        }

        @Override
        public CornerGlass createBlockEntity(BlockPos pos, BlockState state) {
            return new CornerGlass(pos, state);
        }

        @Override
        public net.minecraft.util.shape.VoxelShape getOutlineShape(BlockState state, BlockView world,
                BlockPos pos, net.minecraft.block.ShapeContext context) {
            return CornerGlass.shape(state, false);
        }

        @Override
        public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                  Hand hand, BlockHitResult hit) {
            if (fixedCorner) return ActionResult.PASS;
            if (!CornerGlass.mayOperate(state, pos, player, hand, hit))
                return super.onUse(state, world, pos, player, hand, hit);
            return CornerGlass.use(world, pos, state);
        }


        private final XiamenLine line;

        final boolean fixedCorner;

        public GlassEnd(final XiamenLine line) { this(line,false); }

        GlassEnd(XiamenLine line,boolean fixedCorner) {
            this.fixedCorner=fixedCorner;
            setDefaultState(getDefaultState().with(CornerGlass.OPEN, false));
            this.line = line;
        }

        @Override
        public XiamenLine line() {
            return this.line;
        }

        @Override
        public Item asItem() {
            if (fixedCorner) return itemOrAir(Item.BLOCK_ITEMS.get(this));
            return itemOrAir(XiamenObjects.set(this.line).endItem);
        }
    }

    /**
     * 吊板（y+2）。继承 MTR 的 {@code BlockPSDTop}，只重写三处必须换成本模组方块的地方：
     * 方块实体（要有自己的注册类型）、{@code getStateForNeighborUpdate}（MTR 的静态
     * {@code getActualState} 会把方块换回 MTR 自己的 {@code Blocks.PSD_TOP}）、
     * {@code onUse}（MTR 的 {@code setState} 用 {@code instanceof BlockPSDDoor} 判下层方块）。
     */
    public static final class Top extends BlockPSDTop implements LineAware, WaterResistantBlock {

        private final XiamenLine line;

        @Override
        public net.minecraft.util.shape.VoxelShape getOutlineShape(BlockState state, BlockView world,
                BlockPos pos, net.minecraft.block.ShapeContext context) {
            if (state.get(AIR_LEFT) || state.get(AIR_RIGHT)) return CornerGlass.shape(state, true);
            return super.getOutlineShape(state, world, pos, context);
        }

        public Top(final XiamenLine line) {
            this.line = line;
        }

        @Override
        public XiamenLine line() {
            return this.line;
        }

        @Override
        public BlockEntityMapper createBlockEntity(BlockPos pos, BlockState state) {
            return new TileEntityXiamenPSDTop(pos, state);
        }

        /** MTR 里吊板中键选取给玻璃物品。 */
        @Override
        public Item asItem() {
            return itemOrAir(XiamenObjects.set(this.line).glassItem);
        }

        @Override
        public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                    WorldAccess world, BlockPos pos, BlockPos neighborPos) {
            if (direction == Direction.DOWN
                    && IBlock.getStatePropertySafe(state, PERSISTENT) == EnumPersistent.NONE
                    && !(neighborState.getBlock() instanceof BlockPSDAPGBase)) {
                return Blocks.AIR.getDefaultState();
            }
            return actualState(world, pos);
        }

        @Override
        public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                 Hand hand, BlockHitResult hit) {
            // 两个物品，语义和 MTR 的 BlockPSDTop#use 完全一致（javap 依据：
            //   getstatic mtr/Items.BRUSH … / getstatic net/minecraft/class_1802.field_8868
            //   后者在 1.20.1 里就是 Items.SHEARS）：
            //   - **MTR 的刷子**（mtr:brush，mtr.Items.BRUSH，不是原版 minecraft:brush）
            //     → cycle ARROW_DIRECTION，同步到配对的另一半；
            //   - **原版剪刀 Items.SHEARS** → 切换 PERSISTENT：
            //     NONE → 按下方方块给 ARROW(门扇)/ROUTE(玻璃)/BLANK(端部)，
            //     再剪一次 → NONE。之前这里误写成 Items.BARRIER，所以剪刀右键什么都切不了。
            final net.minecraft.item.Item brush = mtr.Items.BRUSH.get();
            boolean left = state.get(AIR_LEFT), right = state.get(AIR_RIGHT);
            if ((left || right) && player.getStackInHand(hand).isOf(brush)) {
                if (StandaloneEnd.fixed(world.getBlockState(pos.down()).getBlock())) return ActionResult.PASS;
                if (!world.isClient && world.getBlockEntity(pos) instanceof TileEntityXiamenPSDTop top) {
                    Direction across = state.get(FACING).rotateYClockwise();
                    double offset = (hit.getPos().x - pos.getX() - .5) * across.getOffsetX()
                            + (hit.getPos().z - pos.getZ() - .5) * across.getOffsetZ();
                    top.cycleLabel(left && (!right || offset < 0));
                    top.markDirty();
                    world.updateListeners(pos, state, state, Block.NOTIFY_LISTENERS);
                }
                return ActionResult.success(world.isClient);
            }
            if (player.getStackInHand(hand).isOf(brush) && world.getBlockState(pos.down()).getBlock() instanceof Glass)
                return PanelPair.brush(world,pos,player,hit,true);
            return IBlock.checkHoldingItem(world, player, item -> {
                Direction facing = IBlock.getStatePropertySafe(state, FACING);
                if (item == brush) {
                    world.setBlockState(pos, state.cycle(ARROW_DIRECTION));
                    // Sliding-door headers only share direction with the other sliding leaf.
                    int step=PanelPair.step(state.get(SIDE_EXTENDED));
                    var mate=pos.offset(facing.rotateYClockwise(),step);
                    var other=world.getBlockState(mate);
                    if (step!=0 && other.isOf(this) && other.get(FACING)==facing && PanelPair.step(other.get(SIDE_EXTENDED))==-step
                            && world.getBlockState(pos.down()).getBlock() instanceof Door
                            && world.getBlockState(mate.down()).getBlock() instanceof Door)
                        world.setBlockState(mate,other.with(ARROW_DIRECTION,state.cycle(ARROW_DIRECTION).get(ARROW_DIRECTION)));
                } else {
                    boolean shouldBePersistent = IBlock.getStatePropertySafe(state, PERSISTENT) == EnumPersistent.NONE;
                    this.setState(world, pos, shouldBePersistent);
                    this.propagate(world, pos, facing.rotateYClockwise(),
                            offsetPos -> this.setState(world, offsetPos, shouldBePersistent), 1);
                    this.propagate(world, pos, facing.rotateYCounterclockwise(),
                            offsetPos -> this.setState(world, offsetPos, shouldBePersistent), 1);
                }
            }, null, brush, Items.SHEARS);
        }

        /** MTR {@code setState} 的等价物，判据换成 MTR 的三个基类。 */
        private void setState(World world, BlockPos pos, boolean persistent) {
            Block blockBelow = world.getBlockState(pos.down()).getBlock();
            if (!(blockBelow instanceof BlockPSDAPGBase)) {
                return;
            }
            EnumPersistent value;
            if (!persistent) {
                value = EnumPersistent.NONE;
            } else if (blockBelow instanceof BlockPSDAPGDoorBase) {
                value = EnumPersistent.ARROW;
            } else if (blockBelow instanceof BlockPSDAPGGlassEndBase) {
                value = EnumPersistent.BLANK;
            } else {
                value = EnumPersistent.ROUTE;
            }
            world.setBlockState(pos, world.getBlockState(pos).with(PERSISTENT, value));
        }

        /**
         * MTR {@code BlockPSDTop#getActualState} 的等价物 —— 唯一区别是「默认态」取本模组吊板的
         * 默认态（MTR 那个写死 {@code Blocks.PSD_TOP}，会把方块偷偷换回去）。
         */
        public static BlockState actualState(BlockView world, BlockPos pos) {
            Direction facing = null;
            IBlock.EnumSide side = null;
            boolean airLeft = false;
            boolean airRight = false;

            BlockState stateBelow = world.getBlockState(pos.down());
            Block blockBelow = stateBelow.getBlock();
            if (blockBelow instanceof BlockPSDAPGBase) {
                side = blockBelow instanceof BlockPSDAPGDoorBase
                        ? IBlock.getStatePropertySafe(stateBelow, IBlock.SIDE)
                        : IBlock.getStatePropertySafe(stateBelow, IBlock.SIDE_EXTENDED);
                if (blockBelow instanceof BlockPSDAPGGlassEndBase) {
                    if (IBlock.getStatePropertySafe(stateBelow,
                            BlockPSDAPGGlassEndBase.TOUCHING_LEFT) == BlockPSDAPGGlassEndBase.EnumPSDAPGGlassEndSide.AIR) {
                        airLeft = true;
                    }
                    if (IBlock.getStatePropertySafe(stateBelow,
                            BlockPSDAPGGlassEndBase.TOUCHING_RIGHT) == BlockPSDAPGGlassEndBase.EnumPSDAPGGlassEndSide.AIR) {
                        airRight = true;
                    }
                }
                facing = IBlock.getStatePropertySafe(stateBelow, FACING);
            }

            BlockState oldState = world.getBlockState(pos);
            BlockState base = oldState.getBlock() instanceof Top
                    ? oldState
                    : XiamenObjects.set(XiamenObjects.lineOf(blockBelow)).top.getDefaultState();
            if (blockBelow instanceof Glass && oldState.getBlock() instanceof Top && oldState.get(FACING)==facing)
                side=PanelPair.headerSide(world,pos,oldState,side);
            BlockState newState = base.with(AIR_LEFT, airLeft).with(AIR_RIGHT, airRight);
            if (facing != null) {
                newState = newState.with(FACING, facing);
            }
            if (side != null) {
                newState = newState.with(SIDE_EXTENDED, side);
            }
            return newState;
        }
    }

    /**
     * 吊板方块实体 —— 继承 MTR 的 {@code TileEntityRouteBase}。
     *
     * <p><b>动态绘制全靠这里</b>：MTR 的 {@code RenderPSDTop}（→ {@code RenderRouteBase}）每帧调
     * {@code getPlatformId(ClientData.PLATFORMS, ClientData.DATA_CACHE)} 把方块位置换算成站台 id，
     * 再用站台 / 车站 / 线路数据现画站名、线路图、色带和方向箭头（JS 脚本包也走这条数据链）。
     */
    public static final class TileEntityXiamenPSDTop extends BlockPSDTop.TileEntityRouteBase implements PanelSelection.Host {
        private PanelSelection selection=PanelSelection.AUTO;
        @Override public PanelSelection selection(){return selection;}
        @Override public void selection(PanelSelection value){selection=value;}

        // Two separate 2-bit counters. Zero preserves each side's original inscription.
        private int labels;
        int label(boolean left) {
            return ((labels >> (left ? 0 : 2)) + (left ? 2 : 1)) & 3;
        }
        private void cycleLabel(boolean left) {
            int step = left ? 1 : 4;
            int mask = 3 * step;
            labels = (labels & ~mask) | ((labels + step) & mask);
        }
        @Override public void readCompoundTag(NbtCompound tag) {
            super.readCompoundTag(tag);
            selection=PanelSelection.read(tag);
            labels = tag.getByte("EndLabels") & 15;
        }
        @Override public void writeCompoundTag(NbtCompound tag) {
            super.writeCompoundTag(tag);
            selection.write(tag);
            // Send zero too, so the fourth click resets an already loaded client.
            if (labels != 0 || getCachedState().contains(BlockPSDTop.AIR_LEFT)
                    && (getCachedState().get(BlockPSDTop.AIR_LEFT) || getCachedState().get(BlockPSDTop.AIR_RIGHT)))
                tag.putByte("EndLabels", (byte) labels);
        }
        @Override public NbtCompound toInitialChunkDataNbt() { return createNbt(); }
        @Override public BlockEntityUpdateS2CPacket toUpdatePacket() { return BlockEntityUpdateS2CPacket.create(this); }

        public TileEntityXiamenPSDTop(BlockPos pos, BlockState state) {
            super(XiamenObjects.psdTopEntityType(), pos, state);
        }
    }

    // 半高 APG 屏蔽门（全集）—— 父类与全高 PSD 完全相同，差别只有两处：
    //   1. 放置时不放吊板（{@code BlockPSDTop}），所以整列只有 y+0 / y+1 两格；
    //   2. 门扇渲染器用 MTR 的 type 2（{@code apg_door_*} 贴图）。
    // 这正是 MTR 自己 {@code BlockAPGDoor / BlockAPGGlass / BlockAPGGlassEnd} 的形状
    // （javap：三者都只是 {@code BlockPSDAPG*Base} 的薄壳 + 自己的 asItem / 方块实体）。

    /**
     * APG 门扇（y+0 / y+1，左右两扇对开）。
     *
     * <p>MTR 的 {@code EnumPSDAPGType.APG} 是 {@code (isPSD=false, isOdd=false, isLift=false)}：
     * 宽度 {@code isOdd ? 3 : 2} → <b>2 格</b>，高度检查 {@code isPSD ? 3 : 2} → <b>2 格</b>，
     * 而且<b>不放吊板</b>（{@code ItemPSDAPGBase#useOnBlock} 里那段 {@code if (isPSD)} 才会
     * {@code setBlockState(pos.up(2), BlockPSDTop.getActualState(...))}）。
     *
     * <p>父类是 MTR 自己的 {@code BlockAPGDoor}（它只是 {@code BlockPSDAPGDoorBase} 的薄壳），
     * 这样 {@code BlockPSDAPGBase#isAPG()} 才为 {@code true} —— MTR 用它决定上段的<b>选中框</b>
     * 高度（{@code 9/16} 而不是整格）。列车开门的判据仍然是继承链上的
     * {@code BlockPSDAPGDoorBase}，一条都没变。
     */
    public static final class ApgDoor extends BlockAPGDoor implements LineAware, WaterResistantBlock {

        private final XiamenLine line;

        public ApgDoor(final XiamenLine line) {
            this.line = line;
            // 同 Door：APG 门扇也吃 RenderPSDAPGDoor 的 TEMP 早退，默认态先关掉。
            setDefaultState(withoutTemp(getDefaultState()));
        }

        @Override
        public XiamenLine line() {
            return this.line;
        }

        @Override
        public BlockState getPlacementState(final ItemPlacementContext context) {
            final BlockState state = super.getPlacementState(context);
            return state == null ? null : withoutTemp(state);
        }

        @Override
        public BlockEntityMapper createBlockEntity(BlockPos pos, BlockState state) {
            return new TileEntityXiamenAPGDoor(pos, state);
        }

        @Override
        public Item asItem() {
            return itemOrAir(XiamenObjects.set(this.line).apgDoorItem);
        }
    }

    /** APG 门扇方块实体 —— 列车开门调的 {@code setOpen} 就在 MTR 的父类里。 */
    public static final class TileEntityXiamenAPGDoor extends BlockPSDAPGDoorBase.TileEntityPSDAPGDoorBase {

        public TileEntityXiamenAPGDoor(BlockPos pos, BlockState state) {
            super(XiamenObjects.apgDoorEntityType(), pos, state);
        }
    }

    // Only Fuzhou needs a panel on an isolated bay. Keep MTR's side and arrow
    // properties independent so a multi-bay join can still use its normal propagation.
    static final net.minecraft.state.property.BooleanProperty SINGLE_MAP =
            net.minecraft.state.property.BooleanProperty.of("single_map");

    static final class FuzhouGlass extends ApgGlass {
        FuzhouGlass() {
            super(XiamenLine.FZ);
            setDefaultState(getDefaultState().with(SINGLE_MAP,false));
        }
        @Override protected void appendProperties(net.minecraft.state.StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder);
            builder.add(SINGLE_MAP);
        }
    }

    static final class FuzhouEnd extends ApgEnd {
        FuzhouEnd(boolean fixed) {
            super(XiamenLine.FZ,fixed);
            setDefaultState(getDefaultState().with(SINGLE_MAP,false));
        }
        @Override protected void appendProperties(net.minecraft.state.StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder);
            builder.add(SINGLE_MAP);
        }
    }

    private static ActionResult toggleMap(BlockState state, World world, BlockPos pos, PlayerEntity player) {
        return IBlock.checkHoldingBrush(world,player,() -> world.setBlockState(pos,state.cycle(SINGLE_MAP)));
    }

    /** Keep the APG hitbox and use the same two-column brush rule as full-height panes. */
    public static class ApgGlass extends BlockAPGGlass implements LineAware, WaterResistantBlock {

        private final XiamenLine line;

        /** {@code true} = 纯玻璃版（无线路图）：除了名字与「不画内容」以外与普通玻璃完全一致。 */
        private final boolean plain;

        public ApgGlass(final XiamenLine line) {
            this(line, false);
        }

        /** The Shenzhen plain variant keeps its model but skips the panel renderer. */
        public ApgGlass(final XiamenLine line, final boolean plain) {
            this.line = line;
            this.plain = plain;
        }

        /** 纯玻璃（不画线路图 / 站名 / 方向）。 */
        public boolean isPlain() {
            return this.plain;
        }

        @Override
        public XiamenLine line() {
            return this.line;
        }

        @Override
        public BlockEntityMapper createBlockEntity(BlockPos pos, BlockState state) {
            return new TileEntityXiamenAPGGlass(pos, state);
        }

        @Override
        public Item asItem() {
            // 纯玻璃版有自己的物品（同一个方块 id）；普通玻璃一个字节都没变。
            return this.plain
                    ? itemOrAir(XiamenObjects.plainApgGlassItem())
                    : itemOrAir(XiamenObjects.set(this.line).apgGlassItem);
        }

        @Override public BlockState getStateForNeighborUpdate(BlockState s, Direction d, BlockState n,
                                                                WorldAccess w, BlockPos p, BlockPos near) {
            return PanelPair.afterRemoval(super.getStateForNeighborUpdate(s,d,n,w,p,near),d,n);
        }

        @Override public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                            Hand hand, BlockHitResult hit) {
            if (!player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get())) return ActionResult.PASS;
            boolean upper=state.get(HALF)==DoubleBlockHalf.UPPER;
            boolean panel=upper && hit.getPos().y-pos.getY() > (line==XiamenLine.FZ ? 4.75/16 : .21875);
            return PanelPair.brush(world,upper?pos:pos.up(),player,hit,panel);
        }
    }

    /**
     * APG 玻璃的方块实体 —— 父类是 MTR 的 {@code TileEntityRouteBase}，与吊板（{@code TileEntityPSDTop}）
     * 同一个基类、同一套站台定位逻辑，所以玻璃和吊板画的是<b>同一份</b>线路图数据。
     */
    public static final class TileEntityXiamenAPGGlass extends BlockPSDTop.TileEntityRouteBase implements PanelSelection.Host {
        private PanelSelection selection=PanelSelection.AUTO;
        @Override public PanelSelection selection(){return selection;}
        @Override public void selection(PanelSelection value){selection=value;}

        @Override public void readCompoundTag(NbtCompound tag){super.readCompoundTag(tag);selection=PanelSelection.read(tag);}
        @Override public void writeCompoundTag(NbtCompound tag){super.writeCompoundTag(tag);selection.write(tag);}
        @Override public NbtCompound toInitialChunkDataNbt(){return createNbt();}
        @Override public BlockEntityUpdateS2CPacket toUpdatePacket(){return BlockEntityUpdateS2CPacket.create(this);}
        public TileEntityXiamenAPGGlass(BlockPos pos, BlockState state) {
            super(XiamenObjects.apgGlassEntityType(), pos, state);
        }
    }

    /**
     * APG 端部收口（{@code touching_left} / {@code touching_right}）。
     *
     * <p>父类是 MTR 的 {@code BlockAPGGlassEnd}（{@code BlockPSDAPGGlassEndBase} 的薄壳 + 自己的
     * asItem），同样是为了让 {@code isAPG()} 为 {@code true}（端部选中框高度）。
     */
    public static class ApgEnd extends BlockAPGGlassEnd implements LineAware, WaterResistantBlock, net.minecraft.block.BlockEntityProvider {
        @Override
        protected void appendProperties(net.minecraft.state.StateManager.Builder<Block, BlockState> builder) {
            super.appendProperties(builder);
            builder.add(CornerGlass.OPEN);
        }

        @Override
        public CornerGlass createBlockEntity(BlockPos pos, BlockState state) {
            return new CornerGlass(pos, state);
        }

        @Override
        public net.minecraft.util.shape.VoxelShape getOutlineShape(BlockState state, BlockView world,
                BlockPos pos, net.minecraft.block.ShapeContext context) {
            return CornerGlass.shape(state, false);
        }

        @Override
        public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                                  Hand hand, BlockHitResult hit) {
            if (!fixedCorner && player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get())) {
                var across=state.get(net.minecraft.state.property.Properties.HORIZONTAL_FACING).rotateYClockwise();
                double side=(hit.getPos().x-pos.getX()-.5)*across.getOffsetX()+(hit.getPos().z-pos.getZ()-.5)*across.getOffsetZ();
                if(!state.contains(SINGLE_MAP) || state.get(HALF)==DoubleBlockHalf.LOWER || Math.abs(side)>.34)
                    return CornerGlass.cycleCaption(state,world,pos,player,hit);
            }
            if (state.contains(SINGLE_MAP) && state.get(HALF)==DoubleBlockHalf.UPPER
                    && hit.getPos().y-pos.getY()>4.75/16 && player.getStackInHand(hand).isOf(mtr.Items.BRUSH.get()))
                return toggleMap(state,world,pos,player);
            if (fixedCorner) return ActionResult.PASS;
            if (!CornerGlass.mayOperate(state, pos, player, hand, hit))
                return super.onUse(state, world, pos, player, hand, hit);
            return CornerGlass.use(world, pos, state);
        }


        private final XiamenLine line;

        final boolean fixedCorner;

        public ApgEnd(final XiamenLine line) { this(line,false); }

        ApgEnd(XiamenLine line,boolean fixedCorner) {
            this.fixedCorner=fixedCorner;
            setDefaultState(getDefaultState().with(CornerGlass.OPEN, false));
            this.line = line;
        }

        @Override
        public XiamenLine line() {
            return this.line;
        }

        @Override
        public Item asItem() {
            if (fixedCorner) return itemOrAir(Item.BLOCK_ITEMS.get(this));
            return itemOrAir(XiamenObjects.set(this.line).apgEndItem);
        }
    }
}
