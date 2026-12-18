// 客户端本地玩家那一份绳索配置镜像（渲染器 / 面板读它，保存时发给服务端）。
package dev.js.mtrheadlight.railing;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** 客户端：本地玩家的 {@link RopeConfig}（由服务端快照更新）。只在客户端加载。 */
public final class RopeConfigClient {

    private static volatile RopeConfig current = new RopeConfig();

    private RopeConfigClient() {
    }

    /** 当前渲染用的配置（不为 null）。 */
    public static RopeConfig current() {
        return current;
    }

    /**
     * 服务端推来快照：整份覆盖。这只代表「本地玩家当前配置」（Shift+右键面板编辑 / 以后新建连接用），
     * 已连好的绳索渲染读的是每条连接自己在节点 BE 里的参数快照，不再跟这份全局镜像走。
     */
    public static void set(final RopeConfig cfg) {
        final RopeConfig copy = cfg == null ? new RopeConfig() : cfg.copy();
        copy.clamp();
        current = copy;
    }

    /** 断线 / 退存档：回到默认（纯黑 / 无图标 / 无下垂）。 */
    public static void clear() {
        current = new RopeConfig();
    }

    /** 面板点「完成」：本地立刻生效并发给服务端存盘（只影响以后新建的连接）。 */
    public static void save(final RopeConfig cfg) {
        final RopeConfig copy = cfg == null ? new RopeConfig() : cfg.copy();
        copy.clamp();
        current = copy;
        try {
            ClientPlayNetworking.send(RopeFenceNet.ID, RopeFenceNet.savePacket(copy));
        } catch (final Throwable ignored) {
            // 通道不通（服务器没装 / 断线）：本地这一份仍然生效。
        }
    }
}
