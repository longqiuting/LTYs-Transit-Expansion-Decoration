package dev.js.mtrheadlight.forge.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;

/**
 * 方块染色 shim：Fabric 的 {@code ColorProviderRegistry.BLOCK.register(provider, blocks...)}
 * → Forge 的 {@link RegisterColorHandlersEvent.Block}。
 *
 * <p>Fabric 侧可以在 {@code ClientModInitializer} 里随时注册；Forge 必须等到
 * {@code RegisterColorHandlersEvent.Block}，所以先把（provider, blocks）排队，
 * 由 {@link #onRegisterBlockColours(RegisterColorHandlersEvent.Block)} 回放。
 *
 * <p>Forge 1.19.4 里这个事件早于 {@code FMLClientSetupEvent} 的实测顺序与 1.20.1 相同，
 * 所以 {@code ClientBootstrap} 也在 {@code Renderers} 的初始化钩子里确保客户端初始化跑过。
 */
public final class Colors {

    private static final List<Registration> PENDING = new ArrayList<>();

    private Colors() {
    }

    private static final class Registration {

        private final BlockColor provider;
        private final Block[] blocks;

        private Registration(BlockColor provider, Block[] blocks) {
            this.provider = provider;
            this.blocks = blocks;
        }
    }

    /** {@code ColorProviderRegistry.BLOCK.register(provider, block)} */
    public static void block(BlockColor provider, Block... blocks) {
        if (provider == null || blocks == null || blocks.length == 0) {
            return;
        }
        PENDING.add(new Registration(provider, blocks.clone()));
    }

    /** mod 总线监听器：把攒下的 provider 挂到 Forge 的 BlockColors 上。 */
    public static void onRegisterBlockColours(RegisterColorHandlersEvent.Block event) {
        List<Registration> queued = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Registration registration : queued) {
            for (Block block : registration.blocks) {
                if (block != null) {
                    event.getBlockColors().register(registration.provider, block);
                }
            }
        }
    }
}
