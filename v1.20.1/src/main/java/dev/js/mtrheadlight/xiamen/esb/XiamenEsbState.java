// 紧急停车按钮的存档：一份世界级 PersistentState（data/mtrlte_esb.dat）。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 紧急停车按钮的「谁被扣住了」存档，照 {@code PidsAdSetState} / {@code ClockGlobalState}
 * 的做法存<b>主世界那一份</b>，任意维度共用。
 *
 * <h2>键 = 维度 + 站台 id</h2>
 * <p>不再按车站、也不是「按钮坐标」。绑定到同一个 {@code platformId} 的每一块紧急按钮共用一个
 * {@link Engagement}，于是按任意一块就等于按了整个站台的控制盘（PSL 同理：一个站台一套状态）。
 * 同站的不同站台互不影响。
 *
 * <h2>旧存档兼容</h2>
 * <p>上一版按键 = 维度 + 车站 id，NBT 里只有 {@code StationId}。读档时只认 {@code PlatformId}：
 * 没有该字段（或 ≤ 0）的旧条目<b>直接忽略</b>，不抛异常、不崩 —— 旧扣车记录作废，按钮重新按一次即可。
 */
public final class XiamenEsbState extends PersistentState {

    /** 存档 id / 文件名：{@code data/mtrlte_esb.dat}。 */
    public static final String ID = "mtrlte_esb";

    private static final String TAG_ENTRIES = "Engagements";
    private static final String TAG_DIMENSION = "Dimension";
    private static final String TAG_PLATFORM = "PlatformId";
    private static final String TAG_PLATFORM_NAME = "PlatformName";
    /** 上一版（按车站）的字段，只读出来识别「这是旧条目」。 */
    private static final String TAG_LEGACY_STATION = "StationId";
    private static final String TAG_STATION_NAME = "StationName";
    private static final String TAG_BUTTONS = "Buttons";
    private static final String TAG_TRAINS = "Trains";
    private static final String TAG_BY = "By";
    private static final String TAG_BY_NAME = "ByName";
    private static final String TAG_DISPATCH_UNSUPPORTED = "DispatchUnsupported";

    /** 运行期索引：维度 + 站台 id → 这次扣车。顺序保持插入序，报警音按稳定顺序播。 */
    private final Map<Key, Engagement> entries = new LinkedHashMap<>();

    public XiamenEsbState() {
    }

    /** 读档。 */
    public XiamenEsbState(final NbtCompound nbt) {
        this.read(nbt);
    }

    /** 主世界那一份（没有就建）。{@code server == null} 时给临时对象，调用方别存它。 */
    public static XiamenEsbState get(final MinecraftServer server) {
        if (server == null) {
            return new XiamenEsbState();
        }
        final ServerWorld overworld = server.getOverworld();
        if (overworld == null) {
            return new XiamenEsbState();
        }
        return overworld.getPersistentStateManager()
                .getOrCreate(XiamenEsbState::new, XiamenEsbState::new, ID);
    }

    /** 维度 + 站台 id。 */
    public record Key(RegistryKey<World> dimension, long platformId) {
    }

    /** 一次扣车：哪个站台、按了哪几块按钮、扣住了哪些车、谁按的。 */
    public static final class Engagement {

        public final RegistryKey<World> dimension;
        public final long platformId;
        /** 站名（只用于提示 / 日志，读档时按 MTR 当下数据刷新）。 */
        public String stationName = "";
        /** 站台名（只用于提示 / 日志）。 */
        public String platformName = "";
        /** 同一站台的按钮（报警音在每一块上播；拆方块时从这里删）。 */
        public final Set<BlockPos> buttons = new LinkedHashSet<>();
        /** 已经被 EMERGENCY_STOP 扣住的列车 id。 */
        public final Set<Long> trains = new LinkedHashSet<>();
        /** 按下按钮的玩家（RESUME 需要一个玩家做审计）。 */
        public UUID by;
        public String byName = "";
        /** 没有 YMTR 调度接口（MTR 3.6.7 之前）时的降级状态：只显示提示 + 响报警音，不扣车。 */
        public boolean dispatchUnsupported;
        // Only a live dispatch can restore an alarm. Never serialize this flag.
        boolean awaitingVerification;

        /** Unknown trains may still be loading. Never issue a command while reconciling. */
        void reconcile(Map<Long, Boolean> controlling, boolean graceExpired) {
            boolean confirmed = false;
            for (var it = trains.iterator(); it.hasNext();) {
                Boolean active = controlling.get(it.next());
                if (Boolean.TRUE.equals(active)) confirmed = true;
                else if (active != null || graceExpired) it.remove();
            }
            if (confirmed) awaitingVerification = false;
        }

        public Engagement(final RegistryKey<World> dimension, final long platformId) {
            this.dimension = dimension;
            this.platformId = platformId;
        }

        public Key key() {
            return new Key(this.dimension, this.platformId);
        }
    }

    // ---------------------------------------------------------------- 查询

    @Nullable
    public Engagement find(final RegistryKey<World> dimension, final long platformId) {
        return this.entries.get(new Key(dimension, platformId));
    }

    /** 按方块坐标找：站台数据被删掉 / 改名后仍然能把这块按钮归属的扣车找回来。 */
    @Nullable
    public Engagement findByButton(final RegistryKey<World> dimension, final BlockPos pos) {
        for (final Engagement engagement : this.entries.values()) {
            if (engagement.dimension.equals(dimension) && engagement.buttons.contains(pos)) {
                return engagement;
            }
        }
        return null;
    }

    public Collection<Engagement> all() {
        return new ArrayList<>(this.entries.values());
    }

    /** 上一次存档里是否存在任何扣车（{@code tick} 的空转判断用）。 */
    public boolean isEmpty() {
        return this.entries.isEmpty();
    }

    // ---------------------------------------------------------------- 改动

    public Engagement put(final Engagement engagement) {
        this.entries.put(engagement.key(), engagement);
        this.markDirty();
        return engagement;
    }

    public void remove(final Engagement engagement) {
        if (this.entries.remove(engagement.key()) != null) {
            this.markDirty();
        }
    }

    /** 只改了按钮 / 列车集合里的内容时调一下，保证落盘。 */
    public void touch() {
        this.markDirty();
    }

    // ---------------------------------------------------------------- NBT

    @Override
    public NbtCompound writeNbt(final NbtCompound nbt) {
        final NbtList list = new NbtList();
        for (final Engagement engagement : this.entries.values()) {
            final NbtCompound tag = new NbtCompound();
            tag.putString(TAG_DIMENSION, engagement.dimension.getValue().toString());
            tag.putLong(TAG_PLATFORM, engagement.platformId);
            tag.putString(TAG_PLATFORM_NAME, engagement.platformName == null ? "" : engagement.platformName);
            tag.putString(TAG_STATION_NAME, engagement.stationName == null ? "" : engagement.stationName);
            final long[] buttons = new long[engagement.buttons.size()];
            int i = 0;
            for (final BlockPos pos : engagement.buttons) {
                buttons[i++] = pos.asLong();
            }
            tag.putLongArray(TAG_BUTTONS, buttons);
            final long[] trains = new long[engagement.trains.size()];
            i = 0;
            for (final Long id : engagement.trains) {
                if (id != null) {
                    trains[i++] = id.longValue();
                }
            }
            tag.putLongArray(TAG_TRAINS, trains);
            tag.putString(TAG_BY, engagement.by == null ? "" : engagement.by.toString());
            tag.putString(TAG_BY_NAME, engagement.byName == null ? "" : engagement.byName);
            tag.putBoolean(TAG_DISPATCH_UNSUPPORTED, engagement.dispatchUnsupported);
            list.add(tag);
        }
        nbt.put(TAG_ENTRIES, list);
        return nbt;
    }

    private void read(final NbtCompound nbt) {
        if (!nbt.contains(TAG_ENTRIES, NbtElement.LIST_TYPE)) {
            return;
        }
        final NbtList list = nbt.getList(TAG_ENTRIES, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            final NbtCompound tag = list.getCompound(i);
            try {
                final RegistryKey<World> dimension = dimensionOf(tag.getString(TAG_DIMENSION));
                if (dimension == null) {
                    continue;
                }
                final long platformId = tag.getLong(TAG_PLATFORM);
                if (platformId <= 0L) {
                    // 上一版按车站存的条目（只有 StationId）或损坏条目：忽略、不报错、不崩。
                    if (tag.contains(TAG_LEGACY_STATION)) {
                        LteLog.LOGGER.info("[lte] esb: ignoring legacy station-based engagement (stationId={})",
                                Long.valueOf(tag.getLong(TAG_LEGACY_STATION)));
                    }
                    continue;
                }
                final Engagement engagement = new Engagement(dimension, platformId);
                engagement.stationName = tag.getString(TAG_STATION_NAME);
                engagement.platformName = tag.getString(TAG_PLATFORM_NAME);
                for (final long packed : tag.getLongArray(TAG_BUTTONS)) {
                    engagement.buttons.add(BlockPos.fromLong(packed));
                }
                for (final long trainId : tag.getLongArray(TAG_TRAINS)) {
                    if (trainId != 0L) {
                        engagement.trains.add(Long.valueOf(trainId));
                    }
                }
                final String by = tag.getString(TAG_BY);
                if (!by.isBlank()) {
                    try {
                        engagement.by = UUID.fromString(by);
                    } catch (final IllegalArgumentException ignored) {
                        engagement.by = null;
                    }
                }
                engagement.byName = tag.getString(TAG_BY_NAME);
                engagement.dispatchUnsupported = tag.getBoolean(TAG_DISPATCH_UNSUPPORTED);
                // A prompt-only press has no train to recover after a restart.
                if (engagement.dispatchUnsupported || engagement.trains.isEmpty()) {
                    markDirty();
                    continue;
                }
                engagement.awaitingVerification = true;
                this.entries.put(engagement.key(), engagement);
            } catch (final Throwable t) {
                LteLog.LOGGER.warn("[lte] esb: skipping unreadable engagement entry #{}", Integer.valueOf(i), t);
            }
        }
    }

    @Nullable
    private static RegistryKey<World> dimensionOf(final String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        final Identifier id = Identifier.tryParse(value);
        return id == null ? null : RegistryKey.of(RegistryKeys.WORLD, id);
    }

    /** 调试用：当前内存里的站台 id 列表。 */
    public List<Long> platformIds() {
        final List<Long> ids = new ArrayList<>();
        for (final Engagement engagement : this.entries.values()) {
            ids.add(Long.valueOf(engagement.platformId));
        }
        return ids;
    }
}
