// @Mod 入口：Forge 平台层（1.19.4）。
//
// 业务注册全部在 java-gen 的 dev.js.mtrheadlight.Lted1194（ModInitializer 的 Forge 替身
// CommonInit）与 dev.js.mtrheadlight.xiamen.XiamenClient / security.SecurityClient
// （ClientModInitializer 的替身 ClientInit）里，与 Fabric 树同构。这里只做事件总线接线：
//   1) Reg（DeferredRegister）先绑 mod 总线；
//   2) RegisterEvent 期间跑 Lted1194#onInitialize —— Fabric 是「new 完立刻 register」，
//      Forge 的 Block/Item 构造器会写注册表，注册表在 RegisterEvent 之外是 frozen 的；
//   3) FMLCommonSetupEvent —— 注册后的自检；
//   4) 客户端（Dist.CLIENT 才加载）：FMLClientSetupEvent -> XiamenClient#onInitializeClient。
package dev.js.mtrheadlight.forge;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.Lted1194;
import dev.js.mtrheadlight.forge.platform.Cmds;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Reg;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.RegisterEvent;

@Mod(LtedForge.MOD_ID)
public final class LtedForge {

    public static final String MOD_ID = Reg.MOD_ID;

    public LtedForge() {
        final IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        modBus.addListener(LtedForge::onRegister);
        Reg.register(modBus);

        modBus.addListener(Reg::onRegisterTabs);
        modBus.addListener(Reg::onBuildTabContents);
        modBus.addListener(LtedForge::onCommonSetup);

        Net.installCommonHooks();
        Net.prepareServerChannels();
        MinecraftForge.EVENT_BUS.addListener(Cmds::onRegisterServerCommands);

        if (FMLEnvironment.dist.isClient()) {
            ClientBootstrap.init(modBus);
        }
    }

    /** 注册阶段：在第一个 RegisterEvent 里跑 java-gen 的整套注册流程（只跑一次）。 */
    private static boolean registered;

    private static void onRegister(final RegisterEvent event) {
        if (registered) {
            return;
        }
        registered = true;
        new Lted1194().onInitialize();
    }

    private static void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> LteLog.LOGGER.info("[lte] common setup done for {}", MOD_ID));
    }
}
