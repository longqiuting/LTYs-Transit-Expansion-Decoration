// 「厦门地铁资料取阅栏」的客户端入口：注册方块实体渲染器（两格高的 rawmodel）+ 物品 3D 图标渲染器
// + 刷子单块配置通道（收服务端的「开界面」/「配置变更」包）。
package dev.js.mtrheadlight.xiamen.access;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardSettings;
import dev.js.mtrheadlight.decor.InformationAccessConfigScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * 「厦门地铁资料取阅栏」的客户端部分。
 *
 * <ul>
 *   <li><b>方块</b>：注册 {@link InformationAccessRenderer}（上 / 下两半各自画
 *       {@code rawmodels/information_access_{top,bottom}_{seat,info,amtr,book}.json} 子网格）。
 *       blockstate 只挂粒子模型（没有 elements），没有渲染层要挂；</li>
 *   <li>物品使用预渲染图标。</li>
 *       —— 物品模型 {@code builtin/entity}，图标是整机 3D（上下两半叠起来）；</li>
 *   <li><b>刷子单块配置</b>：收 {@link InformationAccessNet} 的 {@code KIND_OPEN} 开
 *       {@link InformationAccessConfigScreen}（单块模式，保存发回服务端），收 {@code KIND_SYNC}
 *       把新文案写进客户端这一份方块实体（做法同 {@code ClockClient}）。</li>
 * </ul>
 *
 * <p>由 {@code LtedClient}（{@code client} 入口）调用；方块 / 物品 / 方块实体类型在 main 入口的
 * {@link InformationAccessObjects#register()} 里注册。
 */
public final class InformationAccessClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        try {
            BlockEntityRendererRegistry.register(InformationAccessObjects.blockEntityType(),
                    InformationAccessRenderer::new);
            LteLog.LOGGER.info("[lte] information access renderer registered: {} (rawmodels)",
                    InformationAccessRenderer.class.getSimpleName());
        } catch (final Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the information access renderer", t);
        }



        try {
            ClientPlayNetworking.registerGlobalReceiver(InformationAccessNet.ID,
                    (client, handler, buf, sender) -> {
                        final byte kind;
                        final BlockPos pos;
                        final String text;
                        final boolean configured;
                        try {
                            kind = buf.readByte();
                            pos = buf.readBlockPos();
                            if (kind == InformationAccessNet.KIND_OPEN) {
                                text = buf.readString(DashboardSettings.MAX_ACCESS_TEXT);
                                configured = true;
                            } else if (kind == InformationAccessNet.KIND_SYNC) {
                                text = buf.readString(DashboardSettings.MAX_ACCESS_TEXT);
                                configured = buf.readBoolean();
                            } else {
                                return; // 不认识的包袱：忽略。
                            }
                        } catch (final Throwable bad) {
                            return; // 坏包：什么也不做。
                        }
                        // 网络回调在 Netty 线程，开界面 / 改方块实体都必须回到客户端主线程。
                        client.execute(() -> {
                            if (kind == InformationAccessNet.KIND_OPEN) {
                                client.setScreen(new InformationAccessConfigScreen(pos, text));
                            } else {
                                applySynced(client, pos, text, configured);
                            }
                        });
                    });
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] information access config channel (client side) unavailable", t);
        }
    }

    /** 服务端推来的新文案 → 客户端这一份方块实体（只改字段，不落盘、不回推）。 */
    private static void applySynced(final MinecraftClient client, final BlockPos pos,
                                    final String text, final boolean configured) {
        final World world = client.world;
        if (world == null || pos == null) {
            return;
        }
        if (world.getBlockEntity(pos) instanceof final InformationAccessBlockEntity entity) {
            entity.applyClientConfig(text, configured);
        }
    }
}
