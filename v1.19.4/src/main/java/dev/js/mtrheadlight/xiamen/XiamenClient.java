// Xiamen client setup: render layers + block entity renderers.
package dev.js.mtrheadlight.xiamen;

import dev.js.mtrheadlight.LteLog;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;

/**
 * 厦门物件的客户端部分：挂渲染层 + 注册四个方块实体的渲染器。
 *
 * <ul>
 *   <li>门扇：{@link RenderPsdDoor} / {@link RenderPsdApgDoor} —— <b>继承 MTR 的
 *       {@code RenderPSDAPGDoor}</b>（type 0 = PSD、type 2 = APG），几何 / UV / 贴图 id /
 *       门灯 / 开合动画全部是 MTR 那一份代码，只有方块实体是我们自己的；</li>
 *   <li>吊板：{@link XiamenPsdTopRenderer}（{@code extends RenderPSDTop}）；</li>
 *   <li>半高 APG 玻璃：{@link XiamenApgGlassRenderer}（{@code extends RenderAPGGlass}）。</li>
 * </ul>
 *
 * <p>渲染层与 MTR 自己的 {@code MTRClient} 一致：屏蔽门那一族（门 / 玻璃 / 端部 / 吊板）都是
 * {@code RenderLayer.getCutout()}。这些贴图中间是 alpha=0（玻璃），挂 solid 层会把透明像素画成黑色。
 */
public final class XiamenClient implements ClientModInitializer {

    @Override
    @SuppressWarnings("unchecked")
    public void onInitializeClient() {
        // 装饰侧配置最先读：所有配色 / 仪表板都依赖它（未加载时 get() 返回一份出厂默认）。
        try {
            dev.js.mtrheadlight.decor.DecorConfig.load();
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] could not load the decor config on the client", t);
        }
        // 1) 全高 PSD 门扇渲染器
        try {
            @SuppressWarnings({"unchecked", "rawtypes"})
            final BlockEntityRendererFactory<XiamenPsdBlocks.TileEntityXiamenPSDDoor> factory =
                    (BlockEntityRendererFactory) RenderPsdDoor::new;
            BlockEntityRendererRegistry.register(XiamenObjects.psdDoorEntityType(), factory);
            LteLog.LOGGER.info("[lte] xiamen door renderer registered: {}", RenderPsdDoor.class.getName());
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the xiamen door renderer", t);
        }

        // 2) 吊板渲染器
        try {
            BlockEntityRendererRegistry.register(XiamenObjects.psdTopEntityType(), context ->
                    (BlockEntityRenderer<XiamenPsdBlocks.TileEntityXiamenPSDTop>) (Object)
                            new XiamenPsdTopRenderer(context.getRenderDispatcher()));
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the xiamen psd top renderer", t);
        }

        // 3) 半高 APG 门扇渲染器（MTR 的 RenderPSDAPGDoor，type = 2）
        try {
            @SuppressWarnings({"unchecked", "rawtypes"})
            final BlockEntityRendererFactory<XiamenPsdBlocks.TileEntityXiamenAPGDoor> factory =
                    (BlockEntityRendererFactory) RenderPsdApgDoor::new;
            BlockEntityRendererRegistry.register(XiamenObjects.apgDoorEntityType(), factory);
            LteLog.LOGGER.info("[lte] xiamen apg door renderer registered: {}", RenderPsdApgDoor.class.getName());
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the xiamen apg door renderer", t);
        }

        // 4) 半高 APG 玻璃渲染器
        try {
            BlockEntityRendererRegistry.register(XiamenObjects.apgGlassEntityType(), context ->
                    (BlockEntityRenderer<XiamenPsdBlocks.TileEntityXiamenAPGGlass>) (Object)
                            new XiamenApgGlassRenderer(context.getRenderDispatcher()));
            LteLog.LOGGER.info("[lte] xiamen apg glass route map renderer registered: {}",
                    XiamenApgGlassRenderer.class.getName());
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the xiamen apg glass renderer", t);
        }

        // 5) 方块渲染层：每条线路各 7 个方块（厦门 5 条 + 深圳 1 套）。
        for (XiamenLine line : XiamenLine.values()) {
            final XiamenObjects.LineSet set = XiamenObjects.set(line);
            put(set.door, line + " psd door");
            put(set.glass, line + " psd glass");
            put(set.end, line + " psd end");
            put(set.top, line + " psd top");
            put(set.apgDoor, line + " apg door");
            put(set.apgGlass, line + " apg glass");
            put(set.apgEnd, line + " apg end");
        }
        // 深圳「无线路图」纯玻璃（同一套方块类，单独注册的第八块）。
        put(XiamenObjects.plainApgGlass(), "shenzhen plain apg glass");

        // 6) 面板贴图缓存的生命周期（退出 / 断线 / 资源重载时清掉自己注册的贴图）。
        try {
            XiamenPanelCache.registerClientEvents();
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] could not hook the xiamen panel cache lifecycle", t);
        }
        // 7) 深圳那套独立缓存（mtrlte:dynamic/sz_*）自己的生命周期。
        try {
            dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache.registerClientEvents();
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] could not hook the shenzhen route cache lifecycle", t);
        }

        // 8) 装饰物第三批的客户端部分：PSL 面板收包 / 紧急按钮与出口标志的 cutout 层 /
        //    方速屏蔽门三个渲染器。
        try {
            dev.js.mtrheadlight.xiamen.psl.PslObjects.registerClient();
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not set up the PSL client side", t);
        }
        try {
            dev.js.mtrheadlight.xiamen.esb.XiamenEsbObjects.registerClient();
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not set the emergency button render layer", t);
        }
        try {
            dev.js.mtrheadlight.xiamen.exit.ExitSignObjects.registerClient();
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not set the exit sign render layer", t);
        }
        try {
            new dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdClient().onInitializeClient();
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not register the fangsu psd renderers", t);
        }

        // 9) 第四批：机器与显示类装饰物的客户端部分（顺序照 1.20.1 的 LtedClient）。
        client("regional logos", () -> new dev.js.mtrheadlight.region.RegionalLogosClient().onInitializeClient());
        client("fuzhou machine", () ->
                new dev.js.mtrheadlight.region.fuzhou.FuzhouMachinesClient().onInitializeClient());
        client("mosaic tint", dev.js.mtrheadlight.region.hk.MosaicClient::init);
        client("hk destination light", () ->
                BlockEntityRendererRegistry.register(dev.js.mtrheadlight.region.hk.HkDestinationLights.entityType(),
                        context -> new dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer()));
        client("wall signs", () -> new dev.js.mtrheadlight.xiamen.sign.WallSignClient().onInitializeClient());
        client("xiamen pids", () -> new dev.js.mtrheadlight.xiamen.pids.PidsXiamenClient().onInitializeClient());
        client("psd lcd", () -> new dev.js.mtrheadlight.xiamen.pids.PsdLcdClient().onInitializeClient());
        client("xiamen machines", () ->
                new dev.js.mtrheadlight.xiamen.machine.XiamenMachinesClient().onInitializeClient());
        client("power bank charger", () ->
                new dev.js.mtrheadlight.xiamen.charger.ChargerClient().onInitializeClient());
        client("drinks machine", () ->
                new dev.js.mtrheadlight.xiamen.drinks.DrinksMachineClient().onInitializeClient());
        client("clock", dev.js.mtrheadlight.clock.ClockClient::register);

        // 闸机 / eyecandy（几何由 BER 运行时画）—— 从 fabric.mod.json 的 entrypoint 挪到这里，
        // 那些类不是 ClientModInitializer，直接在 entrypoint 里会 ClassCastException。
        client("xiamen ticket gates", dev.js.mtrheadlight.xiamen.ticket.XiamenTicketGateClient::register);
        client("xiamen eyecandy", dev.js.mtrheadlight.xiamen.eyecandy.EyecandyClient::register);

        // 10) 动态贴图的生存期：断线整表释放，每 tick 回收过期的那几张
        //     （不挂的话静态 map 会一直钉住 NativeImage + GL 贴图）。
        //     断线当下不能立刻 destroyTexture —— 本帧可能还有排队未执行的贴图上传
        //     （RenderSystem.replayQueue 在 flipFrame 里跑），先关 NativeImage 会在上传时
        //     抛 "Image is not allocated"。所以只置标记，等 END_CLIENT_TICK（帧已 flip）再释放。
        client("dynamic texture lifecycle", () -> {
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT
                    .register((handler, mc) -> PENDING_TEXTURE_CLEAR = true);
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK
                    .register(mc -> {
                        if (PENDING_TEXTURE_CLEAR) {
                            PENDING_TEXTURE_CLEAR = false;
                            dev.js.mtrheadlight.region.fuzhou.FuzhouLedTextures.clear();
                            dev.js.mtrheadlight.xiamen.pids.PsdLcdTextures.clear();
                            dev.js.mtrheadlight.xiamen.pids.PidsXiamenConsistTextures.clear();
                            dev.js.mtrheadlight.region.hk.DestinationColors.clear();
                            dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer.clear();
                            dev.js.mtrheadlight.bind.PidsStationResolver.resetCaches();
                        }
                        dev.js.mtrheadlight.region.fuzhou.FuzhouLedTextures.sweep();
                        dev.js.mtrheadlight.xiamen.pids.PsdLcdTextures.sweep();
                        dev.js.mtrheadlight.xiamen.pids.PidsXiamenConsistTextures.sweep();
                    });
        });
    }

    /** 跑一段客户端初始化；失败只记 ERROR，不影响别的渲染器。 */
    private static void client(final String what, final Runnable body) {
        try {
            body.run();
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] could not set up the {} client side", what, t);
        }
    }

    private static void put(net.minecraft.block.Block block, String what) {
        if (block == null) {
            return;
        }
        try {
            BlockRenderLayerMap.INSTANCE.putBlock(block, RenderLayer.getCutout());
        } catch (Throwable t) {
            LteLog.LOGGER.warn("[lte] could not set the cutout layer for the xiamen {} block", what, t);
        }
    }

    /** 断线后延迟到下一个 tick 末尾再释放动态贴图（避开本帧排队的贴图上传）。 */
    private static boolean PENDING_TEXTURE_CLEAR;
}
