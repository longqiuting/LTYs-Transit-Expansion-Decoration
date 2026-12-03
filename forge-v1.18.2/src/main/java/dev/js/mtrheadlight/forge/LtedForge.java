// @Mod 入口：Forge 平台层（1.18.2）。
//
// 业务注册全部在 java-gen 的 dev.js.mtrheadlight.Lted1182（ModInitializer 的 Forge 替身
// CommonInit）与 dev.js.mtrheadlight.xiamen.XiamenClient / security.SecurityClient
// （ClientModInitializer 的替身 ClientInit）里，与 Fabric 树同构。这里只做事件总线接线：
//   1) Reg（DeferredRegister）先绑 mod 总线；
//   2) RegisterEvent 期间跑 Lted1182#onInitialize —— Fabric 是「new 完立刻 register」，
//      Forge 的 Block/Item 构造器会写注册表，注册表在 RegisterEvent 之外是 frozen 的；
//   3) FMLCommonSetupEvent —— 注册后的自检 + 把 1.18.2 建不出的自建页签条目折进原版页签；
//   4) 客户端（Dist.CLIENT 才加载）：FMLClientSetupEvent -> XiamenClient#onInitializeClient。
package dev.js.mtrheadlight.forge;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.Lted1182;
import dev.js.mtrheadlight.forge.platform.Cmds;
import dev.js.mtrheadlight.forge.platform.Net;
import dev.js.mtrheadlight.forge.platform.Reg;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(LtedForge.MOD_ID)
public final class LtedForge {

    public static final String MOD_ID = Reg.MOD_ID;

    public LtedForge() {
        final IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        Reg.register(modBus);

        // 1.18.2 没有 RegisterEvent（1.19 才加）：DeferredRegister 自己会在各自的
        // RegistryEvent.Register 里落地，所以 java-gen 的注册流程只要在注册事件之前把条目排好就行。
        // 放在构造器里 = 最早、最确定的时机（此时什么注册表都还没冻结）。
        try {
            new Lted1182().onInitialize();
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] initialisation failed", t);
        }

        // 1.18.2 没有 CreativeModeTabEvent：页签条目在 common setup 里折进原版页签（见 Reg#onCommonSetup）。
        modBus.addListener(LtedForge::onCommonSetup);

        Net.installCommonHooks();
        MinecraftForge.EVENT_BUS.addListener(Cmds::onRegisterServerCommands);

        if (FMLEnvironment.dist.isClient()) {
            ClientBootstrap.init(modBus);
        }
    }

    private static void onCommonSetup(final FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Reg.onCommonSetup();
            LteLog.LOGGER.info("[lte] common setup done for {}", MOD_ID);
        });
    }
}
