// 客户端接线（1.19.2）：只在物理客户端加载（由 LtedForge 在 Dist.CLIENT 下调用）。
package dev.js.mtrheadlight.forge;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.Cmds;
import dev.js.mtrheadlight.forge.platform.Colors;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Renderers;
import dev.js.mtrheadlight.forge.platform.Resources;
import dev.js.mtrheadlight.forge.platform.Ticks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Forge 客户端启动顺序（与 1.20.1 同一套）：
 * <ol>
 *   <li>{@link FMLClientSetupEvent} / {@code EntityRenderersEvent.RegisterRenderers}：跑 java-gen 的
 *       {@code XiamenClient#onInitializeClient()} 与 {@code SecurityClient#onInitializeClient()}，
 *       这里会排队 BER 注册、设置渲染层、建频道、挂客户端接收器；</li>
 *   <li>{@code EntityRenderersEvent.RegisterRenderers}：回放排队的 BER/实体渲染器；</li>
 *   <li>{@code RegisterClientReloadListenersEvent}：注册 PIDS/线路图资源重载监听器；</li>
 *   <li>{@code RegisterColorHandlersEvent.Block}：回放马赛克瓷砖的 tint provider；</li>
 *   <li>{@code TickEvent.ClientTickEvent}：回放 {@code ClientTickEvents.END_CLIENT_TICK}
 *       （LED 点阵贴图回收）；</li>
 *   <li>{@code RegisterClientCommandsEvent}（Forge 总线）：回放 {@code Cmds.register(...)} 攒下的
 *       {@code /mtr_lte}。</li>
 * </ol>
 */
final class ClientBootstrap {

    private ClientBootstrap() {
    }

    static void init(IEventBus modBus) {
        modBus.addListener(ClientBootstrap::onClientSetup);
        modBus.addListener(Renderers::onRegisterRenderers);
        modBus.addListener(Resources::onRegisterClientReloadListeners);
        modBus.addListener(Colors::onRegisterBlockColours);
        // TickEvent is a GAME bus event; registering it on the mod bus throws
        // "not a subtype of IModBusEvent" and kills mod construction.
        MinecraftForge.EVENT_BUS.addListener(Ticks::onClientTick);
        MinecraftForge.EVENT_BUS.addListener(dev.js.mtrheadlight.forge.client.PolePick::onInteractionKey);

        // BER 队列必须在 RegisterRenderers 之前填满：把客户端初始化交给 Renderers 调度（谁先到谁跑）。
        Renderers.setClientInit(() -> {
            new dev.js.mtrheadlight.xiamen.XiamenClient().onInitializeClient();
            try {
                new dev.js.mtrheadlight.security.SecurityClient().onInitializeClient();
            } catch (Throwable t) {
                LteLog.LOGGER.error("[lte] security client init failed", t);
            }
        });

        Net.installClientHooks();
        MinecraftForge.EVENT_BUS.addListener(Cmds::onRegisterClientCommands);

        // ctrl+中键复制属性（Fabric 树是 MinecraftClientPickMixin，Forge 用事件代替）
        dev.js.mtrheadlight.forge.client.ForgeClient.init();
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        // 创造页签必须在第一次打开创造背包之前装好（Forge 的 TABS 是静态数组，客户端初始化阶段最稳）。
        dev.js.mtrheadlight.forge.platform.Reg.installTabs();
        event.enqueueWork(() -> {
            Renderers.ensureClientInit();
            dev.js.mtrheadlight.forge.platform.Colors.flush();
            dev.js.mtrheadlight.pole.PoleClient.ensureRenderer();
        });
    }
}
