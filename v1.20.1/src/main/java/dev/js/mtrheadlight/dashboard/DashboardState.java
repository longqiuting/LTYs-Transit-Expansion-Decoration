// 服务端权威存档：data/mtrlte_dashboard.dat（主世界 PersistentState）。
package dev.js.mtrheadlight.dashboard;

import dev.js.mtrheadlight.security.AirportRules;
import java.util.UUID;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.PersistentState;

/** 权限名单 + 设备全局项的唯一一份服务端存档。 */
public final class DashboardState extends PersistentState {

    /** 存档 id：data/mtrlte_dashboard.dat。 */
    public static final String ID = "mtrlte_dashboard";

    private final DashboardSettings data = new DashboardSettings();

    public DashboardState() {
        DashboardCache.setServerMirror(this.data);
    }

    public DashboardState(final NbtCompound nbt) {
        this.data.readNbt(nbt);
        DashboardCache.setServerMirror(this.data);
    }

    public static DashboardState get(final MinecraftServer server) {
        if (server == null) {
            return new DashboardState();
        }
        final ServerWorld overworld = server.getOverworld();
        if (overworld == null) {
            return new DashboardState();
        }
        return overworld.getPersistentStateManager()
                .getOrCreate(DashboardState::new, DashboardState::new, ID);
    }

    public DashboardSettings.BikeRates bikeRates(){return data.bikeRates();}

    public AirportRules effectiveAirportRules(AirportRules local) {
        return data.effectiveAirportRules(local);
    }

    public boolean gatesAlwaysOpen() { return data.gatesAlwaysOpen(); }

    /** 当前值的副本。 */
    public DashboardSettings get() {
        return this.data.copy();
    }

    /** 客户端整份保存（已知玩家表保持服务端权威）。 */
    public void set(final DashboardSettings incoming) {
        this.data.copyEditableFrom(incoming);
        this.markDirty();
        DashboardCache.setServerMirror(this.data);
    }

    /** 玩家进服登记（UUID + 名字），返回是否有变化。 */
    public boolean registerKnown(final UUID uuid, final String name) {
        final boolean changed = this.data.registerKnown(uuid, name);
        if (changed) {
            this.markDirty();
            DashboardCache.setServerMirror(this.data);
        }
        return changed;
    }

    /**
     * 存档里还没登记服主时，把第一个符合条件的玩家登记为服主：
     * 单人存档宿主 / OP4 / 已被显式允许编辑仪表板的玩家。
     * 这样旧存档（名单把所有人拒掉）进服就能靠宿主或 OP 重新打开仪表板。
     */
    public boolean ensureOwner(final MinecraftServer server, final ServerPlayerEntity player) {
        if (this.data.owner() != null || player == null) {
            return false;
        }
        if (!DashboardRules.isOwnerCandidate(server, player)
                && !Boolean.TRUE.equals(this.data.override(DashboardScope.EDIT, player.getUuid()))) {
            return false;
        }
        return this.claimOwner(player.getUuid());
    }

    /** 无条件把某个玩家钉为服主（当前能保存设置的人，保证存档至少一人能打开面板）。 */
    public boolean claimOwner(final UUID uuid) {
        if (uuid == null || uuid.equals(this.data.owner())) {
            return false;
        }
        this.data.setOwner(uuid);
        this.markDirty();
        DashboardCache.setServerMirror(this.data);
        return true;
    }

    @Override
    public NbtCompound writeNbt(final NbtCompound nbt) {
        this.data.writeNbt(nbt);
        return nbt;
    }
}
