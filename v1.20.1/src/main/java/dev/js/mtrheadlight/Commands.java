package dev.js.mtrheadlight;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.js.mtrheadlight.decor.LtedDashboardScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.text.Text;

/**
 * {@code /mtr_lte} —— LTED（装饰侧）剩下的客户端指令：打开仪表板。
 *
 * <p>{@code /externallights} 仍然作为第二个根保留（改名前的旧名字），两个根由 {@link #root}
 * 同一份构建，不会走岔。
 */
public final class Commands {
    /** Current name. */
    private static final String NAME = "mtr_lte";
    /** Pre-rename name, kept as an alias for one release. */
    private static final String LEGACY_NAME = "externallights";

    private Commands() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(root(ClientCommandManager.literal(NAME)));
            dispatcher.register(root(ClientCommandManager.literal(LEGACY_NAME)));
            LteLog.LOGGER.info("[lte] commands registered: /{}", NAME);
        });
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> root(
            final LiteralArgumentBuilder<FabricClientCommandSource> root) {
        return root.executes(context -> openDashboard(context.getSource()));
    }

    /**
     * {@code /mtr_lte} —— 打开 LTED 仪表板（与仪表板物品右键同一条路径）。
     *
     * <p>成败都<b>只报一次</b>，而且是在界面真的开起来（或真的失败）之后才报 —— 从前这里是
     * 「先排任务、再无条件报『已打开』」，任务里抛什么都看不见，玩家只会看到一句成功。
     * 2026-11-23 的实例日志里就是这么演的：报完「已打开」紧跟一条
     * {@code Error executing task on Client / Failed to load class file ... ZipException}
     * （jar 被写坏），聊天栏依旧只显示「已打开」。
     */
    private static int openDashboard(final FabricClientCommandSource source) {
        // 权限：显示屏/时钟/通用设备可编辑玩家（客户端按快照 + 本地 OP 等级判断；无玩家放行）。
        try {
            final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
            if (source.getPlayer() != null
                    && !dev.js.mtrheadlight.dashboard.DashboardRules.canOpenClient(
                            source.getPlayer(), client.isInSingleplayer())) {
                source.sendFeedback(Text.translatable("message.mtrlte.dashboard.denied"));
                return 0;
            }
        } catch (final Throwable ignored) {
            // 权限判断失败不拦开界面（服务端仍会校验）。
        }
        // 线程与时机都交给 LtedDashboardScreen 统一处理（物品右键走同一段）：
        // 它会把打开动作排到下一帧，并把任何 Throwable 转成一句能发给玩家的话。
        LtedDashboardScreen.openAsync(failure -> {
            if (failure == null) {
                source.sendFeedback(Text.literal("LTED：已打开仪表板"));
            } else {
                source.sendFeedback(Text.literal("LTED：打开失败 —— " + failure
                        + "（详细堆栈见 logs/latest.log 的 [lte] 行）"));
            }
        });
        return 1;
    }
}
