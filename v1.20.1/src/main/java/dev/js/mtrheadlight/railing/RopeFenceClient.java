// 隔离栏（绳索柱）的客户端接线：注册方块实体渲染器、绳索配置面板通道、图标资源重载监听。
package dev.js.mtrheadlight.railing;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleResourceReloadListener;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.profiler.Profiler;

/**
 * 隔离栏 {@code mtrlte:rope_fence} 的客户端接线（由 {@code LtedClient} 初始化时调一次）：
 *
 * <ul>
 *   <li>注册 {@link RopeFenceRenderer}（画柱体 + 绳索 + 平铺图标）；</li>
 *   <li>收 {@link RopeFenceNet} 的 OPEN / SNAPSHOT 包：更新本地玩家配置镜像、打开
 *       {@link RopeFenceConfigScreen}；断线清回默认；</li>
 *   <li>资源重载监听：换资源包 / F3+T 后清掉 {@link RopeIconCache}（重新扫描全部已加载图片 + 重建贴图）。</li>
 * </ul>
 * 每一步各自 try/catch：某一步失败只跳过它自己。
 */
public final class RopeFenceClient {

    private static final Identifier RELOAD_ID = new Identifier(RopeFenceBlocks.NAMESPACE, "rope_icons");

    private RopeFenceClient() {
    }

    /** 注册隔离栏的客户端部分。 */
    public static void register() {
        try {
            BlockEntityRendererRegistry.register(RopeFenceBlocks.entityType(), RopeFenceRenderer::new);
            LteLog.LOGGER.info("[lte] rope fence renderer registered: {}", RopeFenceRenderer.class.getSimpleName());
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the rope fence renderer", t);
        }

        try {
            ClientPlayNetworking.registerGlobalReceiver(RopeFenceNet.ID, (client, handler, buf, sender) -> {
                final byte kind;
                final RopeConfig cfg;
                try {
                    kind = buf.readByte();
                    cfg = RopeConfig.readBuf(buf);
                } catch (Throwable bad) {
                    return; // 坏包：什么也不做。
                }
                client.execute(() -> {
                    if (kind == RopeFenceNet.KIND_OPEN) {
                        RopeConfigClient.set(cfg);
                        client.setScreen(new RopeFenceConfigScreen(cfg));
                    } else if (kind == RopeFenceNet.KIND_SNAPSHOT) {
                        RopeConfigClient.set(cfg);
                    }
                });
            });
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] rope fence config channel (client side) unavailable", t);
        }

        try {
            ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new IconsListener());
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] rope icons: reload listener unavailable", t);
        }

        try {
            ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> RopeConfigClient.clear());
        } catch (Throwable ignored) {
            // 清不掉最多是上一台服务器的配置留着，下次快照覆盖。
        }
    }

    /** 资源重载 → 丢图标扫描表 + 注销动态贴图。 */
    private static final class IconsListener implements SimpleResourceReloadListener<Void> {

        @Override
        public Identifier getFabricId() {
            return RELOAD_ID;
        }

        @Override
        public CompletableFuture<Void> load(final ResourceManager manager, final Profiler profiler,
                                            final Executor executor) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> apply(final Void data, final ResourceManager manager,
                                             final Profiler profiler, final Executor executor) {
            try {
                RopeIconCache.clear();
            } catch (Throwable t) {
                LteLog.LOGGER.warn("[lte] rope icons: could not clear the cache", t);
            }
            return CompletableFuture.completedFuture(null);
        }
    }
}
