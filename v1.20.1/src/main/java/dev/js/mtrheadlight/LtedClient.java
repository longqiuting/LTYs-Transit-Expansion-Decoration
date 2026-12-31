package dev.js.mtrheadlight;

import dev.js.mtrheadlight.decor.DecorClient;
import dev.js.mtrheadlight.decor.DecorConfig;
import dev.js.mtrheadlight.logo.LogoClient;
import dev.js.mtrheadlight.region.RegionalLogosClient;
import dev.js.mtrheadlight.pole.PoleClient;
import dev.js.mtrheadlight.railing.RailingGlassClient;
import dev.js.mtrheadlight.security.SecurityClient;
import dev.js.mtrheadlight.xiamen.XiamenClient;
import dev.js.mtrheadlight.xiamen.charger.ChargerClient;
import dev.js.mtrheadlight.xiamen.dep.DepOnWallClient;
import dev.js.mtrheadlight.xiamen.drinks.DrinksMachineClient;
import dev.js.mtrheadlight.xiamen.fangsu.FangsuPsdClient;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachinesClient;
import dev.js.mtrheadlight.xiamen.pids.PidsXiamenClient;
import dev.js.mtrheadlight.xiamen.pids.PsdLcdClient;
import dev.js.mtrheadlight.xiamen.sign.WallSignClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

/**
 * {@code client} 入口点的 <b>B 侧（LTED / 装饰）</b>：厦门系列方块、PIDS / PSD-LCD、时钟、设备、
 * 装饰物件、方速屏蔽门。
 *
 * <h2>第一件事永远是 {@link DecorConfig#load()}</h2>
 * 装饰侧自己的配置（线路条带 / 门灯配色）放在 {@code config/mtrlte_decor.json}。首次启动要把旧
 * {@code config/mtrlte.json} 里的那几个键读出来 —— 老版本把它们写在优化侧的配置里，
 * 那些类已经不在这个 jar 里了，所以只剩这一处迁移入口。
 *
 * <p>迁移发生在 {@code main} 入口 {@code LteServerDecor}（Fabric 先跑 main 再跑 client，所以它
 * 一定早于这里）；本类这次调用是<b>兜底</b>：文件已经存在时只是一次纯读取。
 *
 * <p>每一条初始化调用都与拆分前的注册顺序一致（渲染器 / 刷子界面 / 声音都按这个顺序挂）。
 */
public final class LtedClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        // 原图仅在玩家选中内置包时覆盖默认贴图。
        if (!ResourceManagerHelper.registerBuiltinResourcePack(
                new Identifier("mtrlte", "lted_hd"),
                FabricLoader.getInstance().getModContainer("mtrlte").orElseThrow(),
                Text.translatable("pack.mtrlte.lted_hd"), ResourcePackActivationType.NORMAL)) {
            LteLog.LOGGER.warn("[LTED] Failed to register the optional HD texture pack");
        }

        // ① 兜底读一次装饰侧配置（main 入口已经迁移过；这里只保证单独走到这一侧时也有一份）。
        DecorConfig.load();

        // 快捷键：在「操作 → 按键绑定 → LTED」里可以改键，默认 K。
        openDashboardKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mtrlte.open_dashboard", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.mtrlte"));
        var bellKey=KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mtrlte.bike_bell",InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B,"key.categories.mtrlte"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while(bellKey.wasPressed())if(client.currentScreen==null && client.player!=null
                    && client.player.getVehicle() instanceof dev.js.mtrheadlight.xiamen.eyecandy.SharedBike)
                net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                        dev.js.mtrheadlight.xiamen.eyecandy.SharedBike.BELL,net.fabricmc.fabric.api.networking.v1.PacketByteBufs.create());
            while (openDashboardKey.wasPressed()) {
                if (client.currentScreen == null) {
                    dev.js.mtrheadlight.decor.LtedDashboardScreen.open();
                }
            }
        });

        // 客户端指令：只剩 /mtr_lte（打开仪表板）。
        Commands.register();

        // LTED 仪表板全局配置（权限 / 设备）的客户端快照接收器。
        dev.js.mtrheadlight.dashboard.DashboardClient.register();

        // ④ 以下是装饰类，顺序不变。
        new XiamenClient().onInitializeClient();
        new RegionalLogosClient().onInitializeClient();
        new dev.js.mtrheadlight.region.fuzhou.FuzhouMachinesClient().onInitializeClient();
        dev.js.mtrheadlight.region.hk.MosaicClient.init();
        dev.js.mtrheadlight.xiamen.psl.PslObjects.registerClient();
        dev.js.mtrheadlight.xiamen.esb.XiamenEsbObjects.registerClient();
        dev.js.mtrheadlight.xiamen.exit.ExitSignObjects.registerClient();
        net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry.register(
                dev.js.mtrheadlight.region.hk.HkDestinationLights.entityType(),
                context -> new dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer());
        new WallSignClient().onInitializeClient();
        new RailingGlassClient().onInitializeClient();
        // 隔离栏（绳索柱）的方块实体渲染器：节点之间的绳索由 BER 拉伸绘制。
        dev.js.mtrheadlight.railing.RopeFenceClient.register();
        new DecorClient().onInitializeClient();
        new PoleClient().onInitializeClient();
        new PidsXiamenClient().onInitializeClient();
        new PsdLcdClient().onInitializeClient();
        new DepOnWallClient().onInitializeClient();
        new LogoClient().onInitializeClient();
        new XiamenMachinesClient().onInitializeClient();
        new ChargerClient().onInitializeClient();
        new dev.js.mtrheadlight.xiamen.access.InformationAccessClient().onInitializeClient();
        new DrinksMachineClient().onInitializeClient();
        new SecurityClient().onInitializeClient();
        new FangsuPsdClient().onInitializeClient();

        // 镜面反射（mtrlte:mirror）：断线/退世界时释放镜像 FBO；渲染钩子在 WorldRenderer 的 client mixin 里。
        try {
            dev.js.mtrheadlight.client.mirror.MirrorRenderer.registerLifecycle();
        } catch (Throwable ignored) {
            // 反射 MVP 出问题不应影响客户端启动；渲染器内部异常会自动禁用。
        }

        // ⑤ 动态贴图的生命周期：断线/换存档整表释放，每秒回收过期贴图。
        //    不挂这个的话，静态 map 会一直钉住 NativeImage + GL 贴图（换存档也赖着不走）。
        //    注意：断线时不能立刻 destroyTexture —— 本帧可能还有排队未执行的贴图上传
        //    （RenderSystem.replayQueue 在 flipFrame 里跑），先关 NativeImage 会在上传时
        //    抛 "Image is not allocated"。所以这里只置标记，等本 tick 结束（帧已 flip）再释放。
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT
                .register((handler, client) -> PENDING_CLEAR = true);
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK
                .register(client -> {
                    if (PENDING_CLEAR) {
                        PENDING_CLEAR = false;
                        dev.js.mtrheadlight.region.fuzhou.FuzhouLedTextures.clear();
                        dev.js.mtrheadlight.xiamen.pids.PsdLcdTextures.clear();
                        dev.js.mtrheadlight.xiamen.pids.PidsXiamenConsistTextures.clear();
                        dev.js.mtrheadlight.region.hk.DestinationColors.clear();
                        dev.js.mtrheadlight.region.hk.HkDestinationLightRenderer.clear();
                        dev.js.mtrheadlight.bind.PidsStationResolver.resetCaches();
                        dev.js.mtrheadlight.xiamen.pids.PidsXiamenRenderer.clearCaches();
                    }
                    // 最短 TTL 为 10 秒；断线清理仍在上方逐 tick 处理。
                    if (++sweepTicks < 20) return;
                    sweepTicks = 0;
                    dev.js.mtrheadlight.region.fuzhou.FuzhouLedTextures.sweep();
                    dev.js.mtrheadlight.xiamen.pids.PsdLcdTextures.sweep();
                    dev.js.mtrheadlight.xiamen.pids.PidsXiamenConsistTextures.sweep();
                });
    }

    /** 断线后延迟到下一个 tick 末尾再释放动态贴图（避开本帧排队的贴图上传）。 */
    private static boolean PENDING_CLEAR;
    private static int sweepTicks;
    private static KeyBinding openDashboardKey;
}
