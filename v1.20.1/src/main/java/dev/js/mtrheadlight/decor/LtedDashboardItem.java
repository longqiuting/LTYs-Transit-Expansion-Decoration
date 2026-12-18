package dev.js.mtrheadlight.decor;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;

import java.util.List;

/**
 * LTED 仪表板（{@code mtrlte:lted_dashboard}）：拿在手上右键，打开 LTED 自己的配置界面
 * （{@link LtedDashboardScreen}）。
 *
 * <h2>只有客户端</h2>
 * 和 LTE 的 {@code lte_dashboard} 同一个做法：
 * <ul>
 *   <li>服务端那一次 {@code use} 直接 {@code PASS} —— 不发包、不产生任何服务端状态；</li>
 *   <li>客户端用<b>反射</b>调 {@link LtedDashboardScreen#open()}：界面类只存在于客户端，
 *       dedicated server 上没有 {@code MinecraftClient}，直接写死调用会让这个物品类在服务端首次
 *       触碰常量池时就有找不到类的风险。反射 + 捕获 {@code Throwable}，服务端上「点一下什么都没发生」
 *       而不是崩；</li>
 *   <li>物品本身两端都注册（{@link LtedCoreItems}，{@code main} 入口）。</li>
 * </ul>
 */
public final class LtedDashboardItem extends Item {

    /** 客户端界面类的类名（反射用，避免编译期硬依赖）。 */
    private static final String SCREEN_CLASS = "dev.js.mtrheadlight.decor.LtedDashboardScreen";

    public LtedDashboardItem(final Settings settings) {
        super(settings);
    }

    @Override
    public TypedActionResult<ItemStack> use(final World world, final PlayerEntity user, final Hand hand) {
        final ItemStack stack = user.getStackInHand(hand);
        if (!world.isClient) {
            // 服务端校验：显示屏/时钟/通用设备可编辑玩家（默认 OP 4；单人/局域网放行）。
            if (user instanceof net.minecraft.server.network.ServerPlayerEntity serverPlayer
                    && world.getServer() != null
                    && !dev.js.mtrheadlight.dashboard.DashboardRules.canEdit(world.getServer(), serverPlayer)) {
                serverPlayer.sendMessage(Text.translatable("message.mtrlte.dashboard.denied"), false);
                return TypedActionResult.fail(stack);
            }
            return TypedActionResult.pass(stack);
        }
        // 客户端本地按快照 + 本地 OP 等级先拦一道（反射调用，保持本类对客户端类零硬依赖）。
        boolean allowed = true;
        try {
            allowed = Boolean.TRUE.equals(Class.forName("dev.js.mtrheadlight.dashboard.DashboardClientGate")
                    .getMethod("canOpen").invoke(null));
        } catch (final Throwable ignored) {
            // 判定失败就交给服务端那条路。
        }
        if (!allowed) {
            user.sendMessage(Text.translatable("message.mtrlte.dashboard.denied"), false);
            return TypedActionResult.fail(stack);
        }
        open();
        return TypedActionResult.success(stack);
    }

    /**
     * 打开 LTED 仪表板（客户端）。
     *
     * @return {@code false} = 这一侧没有客户端类（dedicated server）或调用失败
     */
    public static boolean open() {
        try {
            Class.forName(SCREEN_CLASS).getMethod("open").invoke(null);
            return true;
        } catch (Throwable t) {
            // 以前这里静默吞掉：界面打不开时日志里一个字都没有，没法查。
            dev.js.mtrheadlight.LteLog.LOGGER.warn(
                    "[lte] lted dashboard item: could not open the dashboard", t);
            return false;
        }
    }

    @Override
    public void appendTooltip(final ItemStack stack, final World world,
                              final List<Text> tooltip, final TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.mtrlte.lted_dashboard.hint").formatted(Formatting.GRAY));
    }
}
