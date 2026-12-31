package dev.js.mtrheadlight.xiamen.machine;

import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockEntityProvider;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

/** 刷子配置上下两格的 ui 模式。方速 v2 由服务端打开方速原生购票界面，旧版保留客户端入口。 */
public class XiamenTicketMachineBlock extends XiamenMachineBlock implements BlockEntityProvider {

    /** 这台机器用哪套界面 / 是不是关机。 */
    public static final EnumProperty<TicketUi> UI = EnumProperty.of("ui", TicketUi.class);

    /** 售票机的外形包围盒：下段整格（主体 + 正面斜台），上段整格（新素材上段到 z=16）。 */
    private static final double[] LOWER_BOX = {0.0D, 16.0D, 0.0D, 16.0D};
    private static final double[] UPPER_BOX = {0.0D, 16.0D, 0.0D, 16.0D};

    /** 售票界面 / 电源状态。 */
    public enum TicketUi implements StringIdentifiable {
        /** 方速的售票界面（装了就默认用它，也就是「开机」的默认档）。 */
        FANGSU("fangsu"),
        /** MTR 原版售票机界面。 */
        VANILLA("vanilla"),
        /** 节能关机：整机断电，贴图换成 {@code amtr_ticket_closed}，右键不给界面。 */
        ECO("eco");

        private final String name;

        TicketUi(final String name) {
            this.name = name;
        }

        @Override
        public String asString() {
            return this.name;
        }

        /** 刷子的下一档：方速 → 原版 → 节能关机 → 方速。 */
        public TicketUi next() {
            return switch (this) {
                case FANGSU -> VANILLA;
                case VANILLA -> ECO;
                case ECO -> FANGSU;
            };
        }

        /** 关机态：不开界面、整机用关机贴图。 */
        public boolean poweredOff() {
            return this == ECO;
        }
    }

    public XiamenTicketMachineBlock(final AbstractBlock.Settings settings) {
        // 微光：上段（屏幕）8 级、下段 6 级；节能关机态（ui=eco）整机断电 → 0（不发光）。
        this(settings, LOWER_BOX, UPPER_BOX, "tooltip.mtrlte.ticket_machine_xiamen");
    }

    /**
     * 同一条交互框架，但几何包围盒 / 物品提示换成子类自己的那份（{@code MtrTicketMachineBlock}：
     * 港铁新售票机的模型比厦门那台薄一点，z 只到 15.5）。
     *
     * <p>除了这两个参数，别的（{@code ui} 属性、刷子三档循环、方速 / 原版两套界面、关机贴图切换）
     * 一行都不另写 —— 子类要的只是「换一台机器的外形」。
     *
     * @param settings   方块设置
     * @param lowerBox   下段包围盒 {@code {minX, maxX, minZ, maxZ}}（1/16 格，模型空间）
     * @param upperBox   上段包围盒，同上
     * @param tooltipKey 物品提示的翻译键
     */
    protected XiamenTicketMachineBlock(final AbstractBlock.Settings settings,
                                       final double[] lowerBox, final double[] upperBox,
                                       final String tooltipKey) {
        super(settings.luminance(state -> state.contains(UI) && state.get(UI).poweredOff()
                ? 0 : screenGlowOf(state)), lowerBox, upperBox, tooltipKey);
    }

    /** 新放下的机器默认用哪套界面：装了方速就方速（= 开机默认档；没装方速就是原版）。 */
    public static TicketUi defaultUi() {
        return FangsuTicketUi.loaded() ? TicketUi.FANGSU : TicketUi.VANILLA;
    }

    /**
     * 方速界面标题的翻译键。默认是「厦门地铁售票机」；港铁那台（{@code MtrTicketMachineBlock}）
     * 覆写成自己的键 —— 界面上不该写着别的城市的名字。
     */
    protected String screenTitleKey() {
        return "screen.mtrlte.ticket_machine";
    }

    /** 这台带不带新素材的双行屏幕（走 BER 绘制）；港铁那台仍用原版烘焙模型。 */
    public boolean hasLedScreen() {
        return true;
    }

    /** 默认屏幕文案（港铁覆写成自己的两句默认）。 */
    public String defaultScreenText() {
        if(this==XiamenMachines.brtTicket)return "正常服务|云闪付/微信/支付宝";
        return dev.js.mtrheadlight.machine.MachineConfig.DEFAULT_SIGN;
    }

    /** 默认文字颜色：厦门黄字，港铁覆写成白字。 */
    public int defaultTextColor() {
        if(this==XiamenMachines.brtTicket)return 0x6CFF81;
        return dev.js.mtrheadlight.machine.MachineConfig.DEFAULT_TEXT_COLOR;
    }

    /** 默认显示类型：厦门固定，港铁华丽。 */
    public int defaultDisplayMode() {
        return dev.js.mtrheadlight.machine.MachineConfig.DISPLAY_FIXED;
    }

    /** 带屏的厦门售票机全部几何由 BER 画，方块本身不烘焙模型。 */
    @Override
    public BlockRenderType getRenderType(final BlockState state) {
        return this.hasLedScreen() ? BlockRenderType.INVISIBLE : super.getRenderType(state);
    }

    @Override
    public BlockEntity createBlockEntity(final BlockPos pos, final BlockState state) {
        return new XiamenTicketMachineBlockEntity(pos, state);
    }

    @Override
    protected void appendProperties(final StateManager.Builder<Block, BlockState> builder) {
        super.appendProperties(builder);
        builder.add(UI);
    }

    /**
     * 放置时把 {@code ui} 定成「装了方速就方速」。
     *
     * <p>默认状态本身保持枚举的第一个值（{@code fangsu}），<b>不在构造器里 setDefaultState</b>：
     * 那会在方块注册完成之前就把 {@code getDefaultState()} 用起来，和方速一起装上时会让
     * Minecraft 在 registry 冻结时抛
     * {@code IllegalStateException: Some intrusive holders were not registered}（客户端启动即崩）。
     * 放置路径本来就会写全 FACING / HALF，这里顺手把 UI 也写进去即可。
     */
    @Override
    public BlockState getPlacementState(final ItemPlacementContext ctx) {
        final BlockState placed = super.getPlacementState(ctx);
        return placed == null ? null : placed.with(UI, defaultUi());
    }

    // ------------------------------------------------------------------ 右键

    /** 这台机器当前的界面档（渲染 / 面板都读它）。 */
    public TicketUi uiOf(final BlockState state) {
        final TicketUi ui = state.contains(UI) ? state.get(UI) : TicketUi.VANILLA;
        // 没装方速时，就算存档里旧机器记的是 fangsu，也直接按原版界面处理（不要求玩家手动切）
        if (ui == TicketUi.FANGSU && !FangsuTicketUi.loaded()) {
            return TicketUi.VANILLA;
        }
        return ui;
    }

    @Override
    public ActionResult onUse(final BlockState state, final World world, final BlockPos pos,
                              final PlayerEntity player, final Hand hand, final BlockHitResult hit) {
        if (hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        final BlockPos base = lowerPos(state, pos);

        // ① 刷子：打开统一配置面板（模式 方速/原版/关机 在这里选，不再循环）
        if (player.isHolding(mtr.Items.BRUSH.get())) {
            if (world.isClient) {
                return ActionResult.SUCCESS;
            }
            if (player instanceof final net.minecraft.server.network.ServerPlayerEntity serverPlayer) {
                // 旧存档里这台机器还没有方块实体（以前售票机没有 BE）：打开面板前补建，
                // 否则屏幕文字 / 对齐没地方存，保存时只能改模式。
                ensureTicketEntities(world, base);
                dev.js.mtrheadlight.machine.MachineConfigNet.open(serverPlayer, pos);
            }
            return ActionResult.SUCCESS;
        }

        // ② 节能关机：不给界面，只回一句提示（服务端说，客户端不重复）。
        if (state.get(UI).poweredOff()) {
            if (!world.isClient) {
                player.sendMessage(Text.translatable("message.mtrlte.ticket_machine.powered_off"), true);
            }
            return ActionResult.SUCCESS;
        }

        if (uiOf(state) == TicketUi.FANGSU) {
            if (dev.js.mtrheadlight.machine.CityTickets.usesV2()) {
                if (player instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer) {
                    dev.js.mtrheadlight.machine.FangsuMachines.open(serverPlayer, base);
                }
                return ActionResult.SUCCESS;
            }
            if (world.isClient) {
                if (FangsuTicketUi.open(Text.translatable(screenTitleKey()), base)) {
                    return ActionResult.SUCCESS;
                }
                // 客户端没有方速（服务端装了、客户端没装）：提示一次。
                // 不返回 PASS —— 否则手里的方块会被顺手放在机器上。
                player.sendMessage(Text.translatable("message.mtrlte.ticket_machine.client_missing"), true);
                return ActionResult.SUCCESS;
            }
            return ActionResult.SUCCESS;
        }

        // ④ 原版 MTR 界面：服务端发包（客户端不用做任何事）。
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        openVanilla(world, player);
        return ActionResult.SUCCESS;
    }

    /** 原版（MTR）售票界面的入口：服务端把「开界面」这个包发给点方块的玩家。 */
    private static void openVanilla(final World world, final PlayerEntity player) {
        if (player instanceof ServerPlayerEntity serverPlayer) {
            mtr.packet.PacketTrainDataGuiServer.openTicketMachineScreenS2C(world, serverPlayer);
        }
    }

    /** 上下两格一起改（方块状态变了客户端会自动收到更新，不需要额外的包）。 */
    private static void setUi(final World world, final BlockPos base, final TicketUi ui) {
        for (final BlockPos p : new BlockPos[]{base, base.up()}) {
            final BlockState s = world.getBlockState(p);
            if (s.getBlock() instanceof XiamenTicketMachineBlock) {
                world.setBlockState(p, s.with(UI, ui), Block.NOTIFY_ALL);
            }
        }
    }

    /** 旧存档的机器没有 BE：两格各补建一个（港铁那台 createBlockEntity 返回 null，跳过）。 */
    private static void ensureTicketEntities(final World world, final BlockPos lower) {
        if (world == null || world.isClient) {
            return;
        }
        for (final BlockPos p : new BlockPos[]{lower, lower.up()}) {
            final BlockState s = world.getBlockState(p);
            if (!(s.getBlock() instanceof final XiamenTicketMachineBlock block)
                    || world.getChunk(p).getBlockEntity(p) != null) {
                continue;
            }
            final BlockEntity be = block.createBlockEntity(p, s);
            if (be != null) {
                world.addBlockEntity(be);
                world.updateListeners(p, s, s, 3);
            }
        }
    }
}
