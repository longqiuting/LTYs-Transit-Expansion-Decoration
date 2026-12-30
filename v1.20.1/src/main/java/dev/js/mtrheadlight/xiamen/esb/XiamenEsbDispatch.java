// 服务端：紧急停车按钮 → YMTR(MTR 3.6.7) 的调度紧急停车 + 循环报警音 + 存档。
package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import mtr.data.AreaBase;
import mtr.data.RailwayData;
import mtr.data.Route;
import mtr.data.Siding;
import mtr.data.Station;
import mtr.data.TrainServer;
import mtr.dispatch.TrainDispatchAction;
import mtr.dispatch.TrainDispatchResult;
import mtr.dispatch.TrainDispatchService;
import mtr.dispatch.TrainDispatchStatus;
import mtr.path.PathData;
import net.minecraft.block.Block;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 紧急停车按钮的服务端逻辑。
 *
 * <h2>状态 = 一个站台一套（不是一块按钮一套，也不按车站）</h2>
 * <p>键是 {@code 维度 + 站台 id}（{@link XiamenEsbState.Key}），存在世界级
 * {@link XiamenEsbState} 里。于是：
 * <ul>
 *   <li>绑到同一站台的所有紧急按钮天然共用一份状态 —— 按任意一块等于按整个站台的控制盘，
 *       再按任意一块（包括别的按钮）就放行该站台扣住的车；不需要 UseBlockCallback 拦截，也不需要
 *       额外的「联动包」，因为状态本来就不挂在方块上。同站别的站台不受影响。</li>
 *   <li>读档后先核验实际调度状态，只有仍在紧急制动或扣停的车才恢复提示。</li>
 * </ul>
 *
 * <h2>只停「途经本站台」的列车</h2>
 * <p>不再用 128 格半径。{@link XiamenEsbStations#resolve} 先按 PSL 同一套逻辑把按钮绑到一个
 * {@code platformId}，并取出该站台的轨道；列车 {@code path} 里只要有一段踩在这个站台上就算命中
 * （判据见 {@link XiamenEsbStations#onPlatform}）。找不到站台就一辆都不停，并告诉玩家。
 *
 * <h2>为什么要重试队列</h2>
 * <p>MTR 的 {@code TrainDispatchService} 带按玩家的令牌桶限流（容量 8，恢复 4 条/秒），
 * 每个列车一条命令。一个车站超过 8 台车时，同一 tick 里第 9 条起会拿到
 * {@code RATE_LIMITED}；解除时同理，剩下的车会一直停着。所以被限流的命令进
 * {@link #PENDING}，由 tick 慢慢补发（队列只在内存里 —— 几秒内就该发完）。
 */
public final class XiamenEsbDispatch {

    /** 报警音间隔：60 tick = 3 秒。 */
    public static final int ALARM_PERIOD_TICKS = 60;

    /** 没有 YMTR 调度接口时的红色提示（原来发在聊天栏，现在走屏幕正中提示）。 */
    private static final String DISPATCH_MISSING_TEXT =
            "紧急停车需要 MTR 3.6.7 及以上的调度接口，当前 MTR 版本不支持";

    private static Boolean dispatchClassPresent;

    /** 检查 mtr.dispatch 是否存在；不存在时置 dispatchMissing 并只记一次日志。 */
    private static boolean dispatchClassPresent() {
        if (dispatchClassPresent != null) {
            return dispatchClassPresent.booleanValue();
        }
        try {
            Class.forName("mtr.dispatch.TrainDispatchService");
            dispatchClassPresent = Boolean.TRUE;
            return true;
        } catch (final Throwable t) {
            dispatchClassPresent = Boolean.FALSE;
            if (!dispatchMissing) {
                dispatchMissing = true;
                LteLog.LOGGER.warn("[lte] esb: MTR without mtr.dispatch (need 3.6.7+); emergency stop runs in prompt/alarm-only mode", t);
            }
            return false;
        }
    }

    /** 一次按下当场发出的调度命令上限；其余排队由 tick 每 tick 补一条。 */
    private static final int MAX_DISPATCH_PER_PRESS = 2;

    /** 同站台按钮扫描时的额外留边（格）：按钮常贴在站台边缘外一点。 */
    private static final int BUTTON_SCAN_MARGIN = 8;

    /** 车站再大也只扫中心 ± 这个范围（格），避免一次点击卡住主线程。 */
    private static final int BUTTON_SCAN_LIMIT = 48;

    /** 扫描总步数上限（保险丝）。 */
    private static final int BUTTON_SCAN_BUDGET = 400_000;


    /** 被 MTR 限流、等待补发的命令（每 tick 最多补一条 / 站台）。 */
    private static final Map<XiamenEsbState.Key, Deque<Pending>> PENDING = new HashMap<>();

    private static int tickCounter;

    static void reset() {
        PENDING.clear();
        tickCounter = 0;
        XiamenEsbNet.reset();
    }

    /** 运行期 MTR 没有 {@code mtr.dispatch.*}（3.6.7 之前）时置位：按钮降级成「只提示、不扣车」。 */
    private static volatile boolean dispatchMissing;

    private XiamenEsbDispatch() {
    }

    /** 一条待补发的调度命令。 */
    private record Pending(long trainId, TrainDispatchAction action, UUID by, String byName) {
    }

    /** 命中的列车 + 它所属线路名（拿不到线路就是空串）。 */
    private record Hit(long trainId, String routeName) {
    }

    /** 这块按钮（或者说它绑定的站台）当前是否处于「紧急停车」状态。 */
    public static boolean isEngaged(final ServerWorld world, final BlockPos pos) {
        final MinecraftServer server = world.getServer();
        if (server == null) {
            return false;
        }
        final XiamenEsbState state = XiamenEsbState.get(server);
        var entry = state.findByButton(world.getRegistryKey(), pos);
        if (entry == null) {
            var resolved = XiamenEsbStations.resolve(world, pos);
            if (resolved != null) entry = state.find(world.getRegistryKey(), resolved.platformId());
        }
        return entry != null && !entry.awaitingVerification;
    }

    /**
     * 右键一次：本站台没扣车就扣车（途经本站台的列车全部 EMERGENCY_STOP），
     * 已经扣了就 RESUME 放行（同站台任意一块按钮都行）。
     */
    public static void toggle(final ServerPlayerEntity player, final ServerWorld world, final BlockPos pos) {
        final MinecraftServer server = world.getServer();
        if (server == null) {
            return;
        }
        // 权限：默认所有人可操作（服务器权限要求关闭）；可在仪表板「操作权限」里改成需要 OP 2
        // 或按玩家名单（勾选 = 允许，默认允许，显式拒绝才拦）。由 DashboardRules 统一判定。
        if (!dev.js.mtrheadlight.dashboard.DashboardRules.canEsb(server, player)) {
            player.sendMessage(Text.literal("§c您没有权限操作紧急停车按钮"), false);
            return;
        }
        final XiamenEsbState state = XiamenEsbState.get(server);
        final RegistryKey<World> dimension = world.getRegistryKey();

        // ① 已经扣着车：先按坐标找（站台数据被删也能放行），再按站台找。
        XiamenEsbState.Engagement engaged = state.findByButton(dimension, pos);
        if (engaged == null) {
            final XiamenEsbStations.Resolved resolved = XiamenEsbStations.resolve(world, pos);
            if (resolved != null) {
                engaged = state.find(dimension, resolved.platformId());
            }
        }
        if (engaged != null) {
            if (engaged.awaitingVerification) {
                player.sendMessage(Text.literal("§e正在核验列车紧急停车状态，请稍后重试"), false);
                return;
            }
            release(player, world, engaged);
            return;
        }

        // ② 定位站台（与 PSL 同一套 getClosePlatformId/getPlatformByPos）：找不到就不停车。
        final XiamenEsbStations.Resolved resolved = XiamenEsbStations.resolve(world, pos);
        if (resolved == null) {
            player.sendMessage(Text.literal("§c未绑定MTR站台"), false);
            return;
        }

        // 没有 YMTR（MTR 3.6.7 之前没有 mtr.dispatch）：不扣车，但照样进入紧急状态，
        // 屏幕正中显示红色提示并继续循环播放原本的报警音；再按一次恢复。
        final boolean noDispatch = dispatchMissing || !dispatchClassPresent();
        final List<Hit> hits = noDispatch ? List.of() : findTrainsOnPlatforms(world, resolved);
        final String by = player.getName().getString();
        final UUID uuid = player.getUuid();

        final XiamenEsbState.Engagement engagement =
                new XiamenEsbState.Engagement(dimension, resolved.platformId());
        engagement.stationName = resolved.name();
        engagement.platformName = resolved.platformName();
        engagement.by = uuid;
        engagement.byName = by;
        engagement.dispatchUnsupported = noDispatch;
        engagement.buttons.addAll(discoverButtons(world, resolved, pos));
        engagement.buttons.add(pos);

        final XiamenEsbState.Key key = engagement.key();
        // A new press supersedes any unfinished release for the same platform.
        PENDING.remove(key);
        // 一次按下最多当场发 2 条，其余排队由 tick 每 tick 发 1 条：
        // MTR 的调度会连锁重算路径/广播快照，10 台车同一 tick 发出去会卡住整个服务端。
        int immediate = 0;
        for (final Hit hit : hits) {
            final long trainId = hit.trainId();
            if (immediate >= MAX_DISPATCH_PER_PRESS) {
                enqueue(key, new Pending(trainId, TrainDispatchAction.EMERGENCY_STOP, uuid, by));
                continue;
            }
            final TrainDispatchResult result = execute(player, world, trainId, TrainDispatchAction.EMERGENCY_STOP, by);
            if (result != null && result.ok()) {
                immediate++;
                engagement.trains.add(Long.valueOf(trainId));
            } else if (needsRetry(result)) {
                enqueue(key, new Pending(trainId, TrainDispatchAction.EMERGENCY_STOP, uuid, by));
            } else {
                logRejected(trainId, TrainDispatchAction.EMERGENCY_STOP, result);
            }
        }
        state.put(engagement);

        // 提示不再发聊天栏：发 S2C 包给同维度的在线玩家，客户端在屏幕正中持续显示红色提示。
        XiamenEsbNet.engaged(server, engagement.dimension, engagement.platformId,
                noDispatch ? DISPATCH_MISSING_TEXT
                        : alertText(resolved.name(), resolved.platformName(), routeNames(hits)));
        final int queued = pendingCount(key);
        final int buttons = engagement.buttons.size();
        LteLog.LOGGER.info("[lte] esb engaged at {} {} platform={} ({} train(s) stopped, {} queued, {} button(s))",
                dimension.getValue(), pos, Long.valueOf(engagement.platformId),
                Integer.valueOf(engagement.trains.size()), Integer.valueOf(queued), Integer.valueOf(buttons));
    }

    /**
     * 方块被拆：把它从本站的按钮列表里摘掉；<b>最后一块</b>被拆时才放行，
     * 免得拆掉站台另一头的一块就把车全放了。
     */
    public static void onBlockRemoved(final ServerWorld world, final BlockPos pos, final ServerPlayerEntity player) {
        final MinecraftServer server = world.getServer();
        if (server == null) {
            return;
        }
        final XiamenEsbState state = XiamenEsbState.get(server);
        final RegistryKey<World> dimension = world.getRegistryKey();

        final XiamenEsbState.Engagement engaged = state.findByButton(dimension, pos);
        if (engaged == null) {
            return;
        }
        engaged.buttons.remove(pos);
        state.touch();
        if (!engaged.buttons.isEmpty()) {
            LteLog.LOGGER.info("[lte] esb: button removed at {}; {} button(s) left on platform {}, still engaged",
                    pos, Integer.valueOf(engaged.buttons.size()), Long.valueOf(engaged.platformId));
            return;
        }
        PENDING.remove(engaged.key());
        if (engaged.awaitingVerification) {
            state.remove(engaged);
            return;
        }
        if (player == null) {
            // 没有玩家可用（命令 / 爆炸拆除）：调度接口需要一个玩家做审计，不发 RESUME，
            // 只解除报警音并留日志，免得静默改列车状态。
            state.remove(engaged);
            final MinecraftServer removedServer = world.getServer();
            if (removedServer != null) {
                XiamenEsbNet.cleared(removedServer, engaged.dimension, engaged.platformId);
            }
            LteLog.LOGGER.warn("[lte] esb: last button removed without a player; {} train(s) stay stopped",
                    Integer.valueOf(engaged.trains.size()));
            return;
        }
        release(player, world, engaged);
    }

    /** 每个服务端 tick 一次；只在有状态时干活（状态来自存档，重启后也一样）。 */
    public static void tick(final MinecraftServer server) {
        final XiamenEsbState state = XiamenEsbState.get(server);
        if (state.isEmpty() && PENDING.isEmpty()) {
            return;
        }
        tickCounter++;
        retryPending(server, state);
        if (state.isEmpty() || tickCounter % ALARM_PERIOD_TICKS != 0) {
            return;
        }
        final Map<ServerWorld, Map<Long, Boolean>> snapshots = new HashMap<>();
        for (final XiamenEsbState.Engagement engagement : state.all()) {
            final ServerWorld world = server.getWorld(engagement.dimension);
            if (world == null) {
                continue;
            }
            if (!engagement.trains.isEmpty()) {
                final boolean restoring = engagement.awaitingVerification;
                final int before = engagement.trains.size();
                final var snapshot = snapshots.computeIfAbsent(world, XiamenEsbDispatch::dispatchSnapshot);
                if (snapshot != null) engagement.reconcile(snapshot, tickCounter >= 400);
                if (before != engagement.trains.size()) state.touch();
                if (engagement.trains.isEmpty() && pendingCount(engagement.key()) == 0) {
                    state.remove(engagement);
                    if (!restoring) XiamenEsbNet.cleared(server, engagement.dimension, engagement.platformId);
                    LteLog.LOGGER.info("[lte] esb: cleared inactive platform {} without dispatch", engagement.platformId);
                    continue;
                }
                if (engagement.awaitingVerification) continue;
                if (restoring) XiamenEsbNet.engaged(server, engagement.dimension, engagement.platformId,
                        rebuildAlertText(server, engagement));
            }
            for (final BlockPos pos : engagement.buttons) {
                final var chunk = world.getChunkManager().getWorldChunk(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk != null && XiamenEsbObjects.isButton(chunk.getBlockState(pos).getBlock())) {
                    world.playSound(null, pos, XiamenEmergencyButton.bell(),
                            SoundCategory.BLOCKS, 1.4F, 1.0F);
                }
            }
        }
    }

    // ---------------------------------------------------------------- 内部

    // One snapshot per dimension per alarm interval. Ordinary dispatch HOLD is not an ESB stop.
    @Nullable
    private static Map<Long, Boolean> dispatchSnapshot(final ServerWorld world) {
        try {
            final RailwayData data = RailwayData.getInstance(world);
            if (data == null || data.sidings == null) return null;
            final Map<Long, Boolean> trains = new HashMap<>();
            for (final Siding siding : data.sidings) {
                if (siding == null || siding.getTrains() == null) continue;
                for (final TrainServer train : siding.getTrains()) {
                    if (train != null) trains.put(train.id, train.isDispatchControlling());
                }
            }
            return trains;
        } catch (RuntimeException | LinkageError error) {
            LteLog.LOGGER.debug("[lte] esb: dispatch state unavailable", error);
            return null;
        }
    }

    private static void release(final ServerPlayerEntity player, final ServerWorld world,
                                final XiamenEsbState.Engagement engagement) {
        final MinecraftServer server = world.getServer();
        if (server == null) {
            return;
        }
        final XiamenEsbState state = XiamenEsbState.get(server);
        final String by = player.getName().getString();
        final UUID uuid = player.getUuid();
        // 还没生效的 EMERGENCY_STOP 直接作废（车本来就没停），不需要再 RESUME。
        PENDING.remove(engagement.key());
        final List<Long> trains = new ArrayList<>(engagement.trains);
        for (final Long trainId : trains) {
            if (trainId == null) {
                continue;
            }
            final TrainDispatchResult result = execute(player, world, trainId.longValue(), TrainDispatchAction.RESUME, by);
            if (result != null && result.ok()) {
                continue;
            }
            if (needsRetry(result)) {
                enqueue(engagement.key(), new Pending(trainId.longValue(), TrainDispatchAction.RESUME, uuid, by));
            } else {
                logRejected(trainId.longValue(), TrainDispatchAction.RESUME, result);
            }
        }
        state.remove(engagement);

        // 恢复不再发聊天栏：发 S2C 包清掉同维度在线玩家那里的这条提示。
        XiamenEsbNet.cleared(server, engagement.dimension, engagement.platformId);
        final int queued = pendingCount(engagement.key());
        LteLog.LOGGER.info("[lte] esb released at {} platform={} ({} train(s) resumed, {} queued)",
                world.getRegistryKey().getValue(), Long.valueOf(engagement.platformId),
                Integer.valueOf(trains.size()), Integer.valueOf(queued));
    }

    /** 每 tick 给每个站台补发一条被限流的命令；玩家离线时退回任意在线玩家（MTR 只按 UUID 限流）。 */
    private static void retryPending(final MinecraftServer server, final XiamenEsbState state) {
        if (PENDING.isEmpty()) {
            return;
        }
        for (final Iterator<Map.Entry<XiamenEsbState.Key, Deque<Pending>>> it = PENDING.entrySet().iterator(); it.hasNext();) {
            final Map.Entry<XiamenEsbState.Key, Deque<Pending>> entry = it.next();
            final XiamenEsbState.Key key = entry.getKey();
            final Deque<Pending> queue = entry.getValue();
            final ServerWorld world = server.getWorld(key.dimension());
            if (world == null) {
                it.remove();
                continue;
            }
            final Pending pending = queue.peek();
            if (pending == null) {
                it.remove();
                continue;
            }
            final var active = state.find(key.dimension(), key.platformId());
            if (pending.action() == TrainDispatchAction.EMERGENCY_STOP
                    ? active == null || active.awaitingVerification : active != null) {
                it.remove();
                continue;
            }
            final ServerPlayerEntity player = resolvePlayer(server, pending.by());
            if (player == null) {
                if (server.getPlayerManager().getPlayerList().isEmpty()) {
                    // 一个玩家都没有：没人能当审计人，队列留着等有人上线，但别无限堆。
                    continue;
                }
                queue.poll();
                logRejected(pending.trainId(), pending.action(), null);
                continue;
            }
            final TrainDispatchResult result = execute(player, world, pending.trainId(), pending.action(), pending.byName());
            if (result == null) {
                continue;
            }
            if (result.ok()) {
                queue.poll();
                if (pending.action() == TrainDispatchAction.EMERGENCY_STOP) {
                    final XiamenEsbState.Engagement engagement = state.find(key.dimension(), key.platformId());
                    if (engagement != null && engagement.trains.add(Long.valueOf(pending.trainId()))) {
                        state.touch();
                    }
                }
            } else if (!needsRetry(result)) {
                queue.poll();
                logRejected(pending.trainId(), pending.action(), result);
            }
            if (queue.isEmpty()) {
                it.remove();
            }
        }
    }

    private static ServerPlayerEntity resolvePlayer(final MinecraftServer server, final UUID uuid) {
        if (uuid != null) {
            final ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player != null) {
                return player;
            }
        }
        final List<ServerPlayerEntity> online = server.getPlayerManager().getPlayerList();
        return online.isEmpty() ? null : online.get(0);
    }

    private static TrainDispatchResult execute(final ServerPlayerEntity player, final ServerWorld world,
                                               final long trainId, final TrainDispatchAction action,
                                               final String by) {
        try {
            return TrainDispatchService.execute(player, world, trainId, action, 0L, by, false);
        } catch (final LinkageError e) {
            // 3.6.7 之前没有 mtr.dispatch：只报一次，之后按钮直接走降级提示。
            if (!dispatchMissing) {
                dispatchMissing = true;
                LteLog.LOGGER.warn("[lte] esb: MTR without mtr.dispatch (need 3.6.7+); emergency stop disabled", e);
            }
            return null;
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] esb: train {} {} failed", Long.valueOf(trainId), action, t);
            return null;
        }
    }

    /** 只重试「等一下就能行」的状态；其余（车不在服务中 / 不存在 / 没权限）重试也没用。 */
    private static boolean needsRetry(final TrainDispatchResult result) {
        if (result == null) {
            return false;
        }
        final TrainDispatchStatus status = result.status();
        return status == TrainDispatchStatus.RATE_LIMITED || status == TrainDispatchStatus.SERVER_ERROR;
    }

    private static void logRejected(final long trainId, final TrainDispatchAction action,
                                    final TrainDispatchResult result) {
        LteLog.LOGGER.warn("[lte] esb: train {} {} rejected: {}", Long.valueOf(trainId), action,
                result == null ? "exception" : result.status() + " " + result.detail());
    }

    private static void enqueue(final XiamenEsbState.Key key, final Pending pending) {
        PENDING.computeIfAbsent(key, k -> new ArrayDeque<>()).add(pending);
    }

    private static int pendingCount(final XiamenEsbState.Key key) {
        final Deque<Pending> queue = PENDING.get(key);
        return queue == null ? 0 : queue.size();
    }

    /**
     * 遍历所有 Siding 的列车，只挑「path 里踩在本站台上」的，并把它的线路名一起带出来。
     */
    private static List<Hit> findTrainsOnPlatforms(final ServerWorld world,
                                                   final XiamenEsbStations.Resolved resolved) {
        final List<Hit> hits = new ArrayList<>();
        final RailwayData data;
        try {
            data = RailwayData.getInstance(world);
        } catch (final Throwable t) {
            LteLog.LOGGER.warn("[lte] esb: RailwayData unavailable", t);
            return hits;
        }
        if (data == null || data.sidings == null) {
            return hits;
        }
        // 线路名从 RailwayData#routes（public final Set<Route>）来；Route 继承 NameColorDataBase，
        // 名字是 public 字段 name。列车侧公开 API 只有 TrainServer#getRouteId()，两边按 id 对。
        final Map<Long, String> nameById = new HashMap<>();
        if (data.routes != null) {
            for (final Route route : data.routes) {
                if (route != null) {
                    nameById.put(Long.valueOf(route.id), route.name);
                }
            }
        }
        final Set<Long> platformIds = resolved.platformIds();
        final Set<UUID> platformRails = resolved.platformRails();
        for (final Siding siding : data.sidings) {
            if (siding == null || siding.getTrains() == null) {
                continue;
            }
            for (final TrainServer train : siding.getTrains()) {
                if (train == null || !train.isOnRoute() || !routePassesPlatform(train.path, platformIds, platformRails)) {
                    // 不在运行图里的车（车厂停放 / 已下班）不参与：MTR 会以 TRAIN_OFF_ROUTE 拒绝，
                    // 白白触发一次调度计算，玩家也看不到效果。
                    continue;
                }
                String name = null;
                try {
                    name = nameById.get(Long.valueOf(train.getRouteId()));
                } catch (final Throwable ignored) {
                    // 拿不到 routeId 的异常状态：仍然算命中，只是没有线路名。
                }
                hits.add(new Hit(train.id, name == null ? "" : name));
            }
        }
        return hits;
    }

    private static boolean routePassesPlatform(final List<PathData> path, final Set<Long> platformIds,
                                               final Set<UUID> platformRails) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        for (final PathData segment : path) {
            if (XiamenEsbStations.onPlatform(segment, platformIds, platformRails)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 同一站台的所有紧急按钮。按钮没有方块实体（保持轻量，也不改已有存档里的方块），
     * 所以用一次有界扫描找兄弟：站体矩形（没有就按钮 ±32 格）外扩 {@link #BUTTON_SCAN_MARGIN} 格，
     * 高度按按钮 / 本平台中点上下各 12 格；超出 {@link #BUTTON_SCAN_LIMIT} 或
     * {@link #BUTTON_SCAN_BUDGET} 就截断（只影响报警音的覆盖范围，不影响扣车）。
     * 只收「绑定到同一个 platformId」的按钮（同站别的站台不联动）。
     * 只在「按下按钮」时跑一次，结果随状态落盘。
     */
    private static Set<BlockPos> discoverButtons(final ServerWorld world,
                                                 final XiamenEsbStations.Resolved resolved,
                                                 final BlockPos seed) {
        final Set<BlockPos> found = new LinkedHashSet<>();
        found.add(seed.toImmutable());
        if (XiamenEsbObjects.block() == null && XiamenEsbObjects.line1Block() == null) {
            return found;
        }

        int minX;
        int maxX;
        int minZ;
        int maxZ;
        final long platformId = resolved.platformId();
        final Station station = resolved.station();
        if (station != null && AreaBase.nonNullCorners(station)) {
            final int x1 = Math.min(station.corner1.getLeft().intValue(), station.corner2.getLeft().intValue());
            final int x2 = Math.max(station.corner1.getLeft().intValue(), station.corner2.getLeft().intValue());
            final int z1 = Math.min(station.corner1.getRight().intValue(), station.corner2.getRight().intValue());
            final int z2 = Math.max(station.corner1.getRight().intValue(), station.corner2.getRight().intValue());
            final int cx = (x1 + x2) / 2;
            final int cz = (z1 + z2) / 2;
            minX = Math.max(cx - BUTTON_SCAN_LIMIT, x1 - BUTTON_SCAN_MARGIN);
            maxX = Math.min(cx + BUTTON_SCAN_LIMIT, x2 + BUTTON_SCAN_MARGIN);
            minZ = Math.max(cz - BUTTON_SCAN_LIMIT, z1 - BUTTON_SCAN_MARGIN);
            maxZ = Math.min(cz + BUTTON_SCAN_LIMIT, z2 + BUTTON_SCAN_MARGIN);
        } else {
            minX = seed.getX() - 32;
            maxX = seed.getX() + 32;
            minZ = seed.getZ() - 32;
            maxZ = seed.getZ() + 32;
        }

        int minY = seed.getY() - 12;
        int maxY = seed.getY() + 12;
        try {
            final RailwayData data = RailwayData.getInstance(world);
            for (final BlockPos platform : XiamenEsbStations.platformPositions(data, resolved.platformIds())) {
                minY = Math.min(minY, platform.getY() - 6);
                maxY = Math.max(maxY, platform.getY() + 6);
            }
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] esb: platform heights unavailable for the button scan", t);
        }
        minY = Math.max(world.getBottomY(), minY);
        maxY = Math.min(world.getTopY() - 1, maxY);

        int budget = BUTTON_SCAN_BUDGET;
        final BlockPos.Mutable candidate = new BlockPos.Mutable();
        for (int x = minX & ~15; x <= maxX; x += 16) {
            // 只在已加载的区块里找：getBlockState 对未加载区块会去建/加载区块，扫描不能那么干。
            for (int z = minZ & ~15; z <= maxZ; z += 16) {
                final var chunk = world.getChunkManager().getWorldChunk(x >> 4, z >> 4);
                if (chunk == null) {
                    continue;
                }
                final int xEnd = Math.min(x + 15, maxX);
                final int zEnd = Math.min(z + 15, maxZ);
                for (int bx = Math.max(x, minX); bx <= xEnd; bx++) {
                    for (int bz = Math.max(z, minZ); bz <= zEnd; bz++) {
                        for (int by = minY; by <= maxY; by++) {
                            if (--budget <= 0) {
                                LteLog.LOGGER.warn("[lte] esb: button scan hit the budget; other ESB buttons may be missed");
                                return found;
                            }
                            candidate.set(bx, by, bz);
                            if (!XiamenEsbObjects.isButton(chunk.getBlockState(candidate).getBlock())) {
                                continue;
                            }
                            // 只收同一个站台的按钮：同站别的站台、隔壁车站的按钮都不联动。
                            final XiamenEsbStations.Resolved other = XiamenEsbStations.resolve(world, candidate);
                            if (other != null && other.platformId() == platformId) {
                                found.add(candidate.toImmutable());
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    /** 受影响线路名：去重（保持顺序）、丢空值；一条都识别不到就写「暂无」。 */
    private static String routeNames(final List<Hit> hits) {
        final Set<String> names = new LinkedHashSet<>();
        for (final Hit hit : hits) {
            final String name = hit.routeName();
            if (name != null && !name.isBlank()) {
                names.add(name);
            }
        }
        return names.isEmpty() ? "暂无" : String.join("、", names);
    }

    /** 提示文案（不带 § 颜色符；颜色由客户端绘制时给红色）。地点 = 站名 + 站台名，如【滨港科创园1站台】。 */
    private static String alertText(final String stationName, final String platformName, final String routes) {
        return "【" + locationLabel(stationName, platformName) + "】已实施紧急停车，受影响线路："
                + (routes == null || routes.isBlank() ? "暂无" : routes) + "，等待手动恢复";
    }

    /** 站名 + 站台名；没有站名（name() 退回站台名）时别重复拼一遍。 */
    private static String locationLabel(final String stationName, final String platformName) {
        final String station = stationName == null ? "" : stationName;
        final String platform = platformName == null ? "" : platformName;
        if (platform.isBlank() || platform.equals(station)) {
            return station;
        }
        return station + platform;
    }

    /**
     * 进服补发用：服务端重启后内存里没有当时的提示文本，用存档里的扣车记录现算一份
     * （优先按当前站台重新识别受影响线路；识别不到就写「暂无」）。
     */
    public static String rebuildAlertText(final MinecraftServer server, final XiamenEsbState.Engagement engagement) {
        if (engagement == null) {
            return "";
        }
        if (engagement.dispatchUnsupported) {
            return DISPATCH_MISSING_TEXT;
        }
        String routes = "暂无";
        try {
            final ServerWorld world = server == null ? null : server.getWorld(engagement.dimension);
            if (world != null && !engagement.buttons.isEmpty()) {
                final XiamenEsbStations.Resolved resolved =
                        XiamenEsbStations.resolve(world, engagement.buttons.iterator().next());
                if (resolved != null) {
                    routes = routeNames(findTrainsOnPlatforms(world, resolved));
                }
            }
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] esb: cannot rebuild alert text for platform {}",
                    Long.valueOf(engagement.platformId), t);
        }
        return alertText(engagement.stationName, engagement.platformName, routes);
    }

    /** 当前是否有任何扣车（其它模块 / 调试用）。 */
    public static boolean isAnyEngaged(@Nullable final MinecraftServer server) {
        return server != null && XiamenEsbState.get(server).all().stream().anyMatch(e -> !e.awaitingVerification);
    }
}
