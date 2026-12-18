// 权限判定规则（服务端权威；客户端只用于界面显示 / 本地拦截）。
package dev.js.mtrheadlight.dashboard;

import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 三个范围的基础默认值：
 * <ul>
 *   <li>{@link DashboardScope#PSL} —— 默认允许（保持旧行为），显式拒绝才拦；</li>
 *   <li>{@link DashboardScope#ESB} —— 「需要 OP」开着 → 要求 OP 2；否则默认允许，显式拒绝才拦；</li>
 *   <li>{@link DashboardScope#EDIT} —— 默认 OP 4（与 YMTR 网页仪表板同级），名单里显式允许的非 OP 可额外允许；
 *       单人 / 局域网（非专用服）放行，否则没开作弊的单人存档永远打不开仪表板。</li>
 * </ul>
 */
public final class DashboardRules {

    private DashboardRules() {
    }

    /** 服主（单人存档宿主 / 存档记录的首位 OP4）：权限永远允许，不可取消。 */
    public static boolean isOwnerUuid(final DashboardSettings settings, final UUID uuid) {
        return settings != null && uuid != null && uuid.equals(settings.owner());
    }

    /** 单人存档宿主：集成服里永远是服主。 */
    public static boolean isIntegratedHost(final MinecraftServer server, final ServerPlayerEntity player) {
        return server != null && player != null && !server.isDedicated()
                && server.isHost(player.getGameProfile());
    }

    /** 能否被登记为服主：集成服宿主 / OP4。 */
    public static boolean isOwnerCandidate(final MinecraftServer server, final ServerPlayerEntity player) {
        return isIntegratedHost(server, player) || (player != null && player.hasPermissionLevel(4));
    }

    private static boolean isOwner(final MinecraftServer server, final ServerPlayerEntity player) {
        if (server == null || player == null) {
            return false;
        }
        if (isIntegratedHost(server, player)) {
            return true;
        }
        return isOwnerUuid(DashboardState.get(server).get(), player.getUuid());
    }

    public static boolean canPsl(final MinecraftServer server, final ServerPlayerEntity player) {
        if (server == null || player == null) {
            return true;
        }
        if (isOwner(server, player)) {
            return true;
        }
        return DashboardState.get(server).get().allowed(DashboardScope.PSL, player.getUuid(), true);
    }

    public static boolean canEsb(final MinecraftServer server, final ServerPlayerEntity player) {
        if (server == null || player == null) {
            return true;
        }
        if (isOwner(server, player)) {
            return true;
        }
        final DashboardSettings settings = DashboardState.get(server).get();
        if (settings.esbRequireOp()) {
            return player.hasPermissionLevel(2);
        }
        return settings.allowed(DashboardScope.ESB, player.getUuid(), true);
    }

    public static boolean canEdit(final MinecraftServer server, final ServerPlayerEntity player) {
        if (server == null || player == null) {
            return true;
        }
        if (isOwner(server, player)) {
            return true;
        }
        final DashboardSettings settings = DashboardState.get(server).get();
        final Boolean override = settings.override(DashboardScope.EDIT, player.getUuid());
        if (override != null) {
            return override.booleanValue();
        }
        return player.hasPermissionLevel(4) || !server.isDedicated();
    }

    /** 客户端本地判断（快照 + 本地 OP 等级）；没有玩家（标题界面）放行。 */
    public static boolean canOpenClient(final net.minecraft.entity.player.PlayerEntity player,
                                        final boolean singleplayer) {
        if (player == null) {
            return true;
        }
        if (singleplayer) {
            return true;
        }
        final DashboardSettings settings = DashboardCache.live();
        if (isOwnerUuid(settings, player.getUuid())) {
            return true;
        }
        final Boolean override = settings.override(DashboardScope.EDIT, player.getUuid());
        if (override != null) {
            return override.booleanValue();
        }
        return player.hasPermissionLevel(4);
    }

    /** 客户端界面显示用：这一行是否勾选（允许）。EDIT 范围对未知他人默认不显示为允许。 */
    public static boolean shownAllowed(final DashboardSettings settings, final DashboardScope scope,
                                       final UUID uuid, final UUID self, final boolean selfOp4,
                                       final boolean singleplayer) {
        if (isOwnerUuid(settings, uuid)) {
            return true;
        }
        final Boolean override = settings.override(scope, uuid);
        if (override != null) {
            return override.booleanValue();
        }
        return switch (scope) {
            case PSL, ESB -> true;
            case EDIT -> uuid != null && uuid.equals(self) && (selfOp4 || singleplayer);
        };
    }
}
