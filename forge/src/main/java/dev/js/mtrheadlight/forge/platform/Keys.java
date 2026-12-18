package dev.js.mtrheadlight.forge.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import org.apache.commons.lang3.ArrayUtils;

/**
 * 按键绑定 shim：Fabric 的 {@code KeyBindingHelper.registerKeyBinding(mapping)} →
 * Forge 的 {@link RegisterKeyMappingsEvent}。
 *
 * <p>Forge 只在 {@code RegisterKeyMappingsEvent} 里把按键加进 {@code Options.keyMappings}；
 * 客户端初始化可能早于或晚于该事件，所以这里两条路都留着：事件在跑时直接注册，事件已过则
 * 直接追加到当前 {@code Options}；都还没到时先排队，事件回调里先触发一次客户端初始化再回放。
 */
public final class Keys {

    private static final List<KeyMapping> PENDING = new ArrayList<>();
    private static RegisterKeyMappingsEvent activeEvent;
    private static boolean eventFired;

    private Keys() {
    }

    /** {@code KeyBindingHelper.registerKeyBinding(new KeyMapping(...))} */
    public static KeyMapping register(KeyMapping mapping) {
        if (mapping == null) {
            return null;
        }
        if (activeEvent != null) {
            activeEvent.register(mapping);
            return mapping;
        }
        if (eventFired) {
            Minecraft client = Minecraft.getInstance();
            if (client != null && client.options != null) {
                client.options.keyMappings = ArrayUtils.add(client.options.keyMappings, mapping);
            }
            return mapping;
        }
        PENDING.add(mapping);
        return mapping;
    }

    /** mod 总线监听器（ClientBootstrap 挂 {@code RegisterKeyMappingsEvent}）。 */
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        eventFired = true;
        activeEvent = event;
        try {
            // 客户端的按键在 LtedClient#onInitializeClient 的第一段注册，确保它已经跑过。
            Renderers.ensureClientInit();
        } catch (Throwable ignored) {
            // 初始化异常由 Renderers 自己记录，这里不能拦住按键注册
        }
        for (KeyMapping mapping : List.copyOf(PENDING)) {
            event.register(mapping);
        }
        PENDING.clear();
        activeEvent = null;
    }
}
