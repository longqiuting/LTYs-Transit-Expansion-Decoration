// 售票机 / 票务处理机的客户端部分：注册查询机的 BER；方速售票界面的桥仍然是懒加载。
package dev.js.mtrheadlight.xiamen.machine;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;

/** Register terminal renderers. Fangsu integration stays lazy until the first interaction. */
public final class XiamenMachinesClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        dev.js.mtrheadlight.machine.MachineConfigClient.init();
        ConcourseScreen.register();
        dev.js.mtrheadlight.xiamen.FixtureRenderer.register();
        BlockEntityRendererRegistry.register(XiamenMachines.concourseType,ConcourseRenderer::new);
        // 票务处理机的渲染器：失败只记日志，不影响方速那条懒加载路径。
        try {
            BlockEntityRendererRegistry.register(XiamenMachines.balanceEntityType(),
                    XiamenBalanceMachineRenderer::new);
            LteLog.LOGGER.info("[lte] ticket terminal renderer registered: {} (rawmodels)",
                    XiamenBalanceMachineRenderer.class.getSimpleName());
            BlockEntityRendererRegistry.register(XiamenMachines.ticketEntityType(),
                    XiamenTicketMachineRenderer::new);
            LteLog.LOGGER.info("[lte] xiamen ticket machine renderer registered: {} (rawmodels + screen text)",
                    XiamenTicketMachineRenderer.class.getSimpleName());
            BlockEntityRendererRegistry.register(dev.js.mtrheadlight.region.RegionalMachines.ticketEntityType(),
                    dev.js.mtrheadlight.region.MtrTicketMachineRenderer::new);
            LteLog.LOGGER.info("[lte] mtr ticket machine renderer registered: {} (rawmodels + screen text)",
                    dev.js.mtrheadlight.region.MtrTicketMachineRenderer.class.getSimpleName());
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the ticket terminal renderer", t);
        }
        // 方速的类**一个字都不能在这里碰**，见类注释。
    }
}
