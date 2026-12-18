package dev.js.mtrheadlight.forge.platform;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraftforge.event.TickEvent;

/**
 * 客户端 tick shim：Fabric 的 {@code ClientTickEvents.END_CLIENT_TICK} → Forge 的
 * {@link TickEvent.ClientTickEvent}（只看 {@code END} 相位，与 Fabric 语义一致）。
 *
 * <p>回调在 {@code ClientBootstrap} 里由 mod 事件总线挂载（客户端专属，不能提到双端代码里）。
 */
public final class Ticks {

    private static final List<Consumer<Minecraft>> CLIENT_TICK = new ArrayList<>();
    private static final List<Runnable> CLIENT_STOPPING = new ArrayList<>();

    private Ticks() {
    }

    /** {@code ClientTickEvents.END_CLIENT_TICK.register(client -> ...)} */
    public static void client(Consumer<Minecraft> listener) {
        if (listener != null) {
            CLIENT_TICK.add(listener);
        }
    }

    /** {@code ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ...)} */
    public static void clientStopping(Runnable listener) {
        if (listener != null) {
            CLIENT_STOPPING.add(listener);
        }
    }

    /** 由 {@code Net} 的断线/登出钩子调用（CLIENT_STOPPING 的 Forge 等价时机）。 */
    public static void runClientStopping() {
        for (Runnable listener : CLIENT_STOPPING) {
            try {
                listener.run();
            } catch (Throwable ignored) {
            }
        }
    }

    /** mod 总线监听器（ClientBootstrap 挂 {@code TickEvent.ClientTickEvent}）。 */
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        for (Consumer<Minecraft> listener : CLIENT_TICK) {
            try {
                listener.accept(client);
            } catch (Throwable ignored) {
                // 单个监听器出错不能打断每 tick 的循环
            }
        }
    }
}
