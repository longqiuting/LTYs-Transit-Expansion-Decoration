// 福州地铁售票机的客户端接线：注册渲染器 + 收「打开配置面板」的包。
package dev.js.mtrheadlight.region.fuzhou;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.forge.platform.ClientInit;
import dev.js.mtrheadlight.forge.platform.Renderers;

/**
 * 售票机渲染器 + 配置面板的客户端入口。
 *
 * <p>mojmap 版（与 Fabric 侧 {@code FuzhouMachinesClient.java} 一一对应）：
 * {@code ClientModInitializer} → {@link ClientInit}，
 * {@code BlockEntityRendererRegistry.register} → {@link Renderers#ber}（Forge 必须先排队、
 * 由 {@code EntityRenderersEvent.RegisterRenderers} 回放），
 * {@code MachineConfigClient.init()} 内容不变。
 */
public final class FuzhouMachinesClient implements ClientInit {

    @Override
    public void onInitializeClient() {
        try {
            final var type = FuzhouMachines.entityType();
            if (type != null) {
                Renderers.ber(type, FuzhouMachineRenderer::new);
                LteLog.LOGGER.info("[lte] fuzhou machine renderer queued");
            }
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] fuzhou machine renderer unavailable", t);
        }
        try {
            dev.js.mtrheadlight.machine.MachineConfigClient.init();
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] machine config panel unavailable on the client", t);
        }
    }
}
