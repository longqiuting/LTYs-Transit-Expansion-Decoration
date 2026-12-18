package dev.js.mtrheadlight;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.js.mtrheadlight.decor.LtedDashboardScreen;
import net.minecraft.text.Text;

/**
 * 模组列表里的「配置」按钮 —— 打开 LTED 仪表板（{@link LtedDashboardScreen}），
 * 与 {@code mtrlte:lted_dashboard} 物品右键、{@code /mtr_lte} 同一条路径。
 *
 * <p>只挂在客户端的 {@code modmenu} 入口上；Mod Menu 没装时这个类不会被加载。
 */
public final class ModMenuIntegration implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> {
            try {
                final net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
                if (client.player != null
                        && !dev.js.mtrheadlight.dashboard.DashboardRules.canOpenClient(
                                client.player, client.isInSingleplayer())) {
                    client.player.sendMessage(Text.translatable("message.mtrlte.dashboard.denied"), false);
                    return parent;
                }
                return new LtedDashboardScreen(parent);
            } catch (Throwable t) {
                // 模组列表里点「配置」不该把整个界面列表带崩：记一行，退回上一页。
                dev.js.mtrheadlight.LteLog.LOGGER.warn("[lte] could not build the LTED dashboard screen", t);
                return parent;
            }
        };
    }
}
