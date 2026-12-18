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
import net.minecraftforge.event.RegistryEvent;
import net.minecraft.world.level.block.Block;

@Mod(LtedForge.MOD_ID)
public final class LtedForge {

    public static final String MOD_ID = Reg.MOD_ID;

    public LtedForge() {
        final IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        Reg.register(modBus);

        // 1.18.2 在 mod 构造阶段注册表已冻结（Block/Item 构造器要写 intrusive holder）。
        // 先解冻再整段注册；Forge 会在 LOADING 阶段重新冻结并校验 holder。
        net.minecraftforge.registries.GameData.unfreezeData();
        try {
            new Lted1182().onInitialize();
        } catch (Throwable t) {
            LteLog.LOGGER.error("[lte] initialisation failed", t);
        }

        // 1.18.2 没有 CreativeModeTabEvent：自建页签在客户端初始化时装（见 Reg#installTabs）。
        modBus.addListener(LtedForge::onCommonSetup);

        Net.installCommonHooks();
        Net.prepareServerChannels();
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
