// 隔离栏绳索分段方块（mtrlte:rope_segment）的服务端管理器：
// 按节点连接表（每条连接自带参数快照）计算绳索经过每格的局部形状，放置 / 更新 / 清除分段方块；
// 分段方块自身的 BE 在区块重载后登记，自检发现端点链已不存在就自行移除（orphan 清理）。
// 所有世界查询都在服务端主线程 tick 里做（并先查 chunkReady，避免在区块加载途中阻塞等区块）。
package dev.js.mtrheadlight.railing;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

import dev.js.mtrheadlight.LteLog;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

/**
 * 绳索分段方块的管理器（只在服务端实际做事；客户端只读同步下来的分段方块 BE 形状）。
 *
 * <h2>数据流</h2>
 * <ul>
 *   <li>节点 {@code markLinksChanged} / BE 加载 / 节点拆除 → 登记 {@code pendingNodes}；</li>
 *   <li>服务端 tick：对每个待处理节点，校验它参与的旧连接（链没了就清掉对应分段方块），
 *       再对每条仍有效的连接（坐标小的一端算一次）按该连接自己的 {@code RopeConfig.sag} 算形状，
 *       写入路径每格的分段方块（空气格才放；已有非空气方块跳过该格；节点格不替换）；</li>
 *   <li>分段方块 BE 区块加载时登记进 {@code pairCells} 与 orphan 队列，tick 里分批自检：
 *       端点链不存在就删掉自己的 piece，空了就把方块移掉。</li>
 * </ul>
 */
public final class RopeSegmentManager {

    private static final Map<World, WorldState> WORLDS = new WeakHashMap<>();
    /** 每 tick 最多自检多少个分段方块（轮询队列，避免卡顿）。 */
    private static final int ORPHAN_CHECKS_PER_TICK = 16;

    private static boolean loggedError;

    private static final class WorldState {
        final WeakReference<World> worldRef;
        /** 已知的隔离栏节点（含区块加载时登记的）。 */
        final Set<BlockPos> nodes = ConcurrentHashMap.newKeySet();
        /** 待重算的节点（下次 tick 主线程处理）。 */
        final Set<BlockPos> pendingNodes = ConcurrentHashMap.newKeySet();
        /** 连接（两端节点坐标对）→ 放置了该连接 piece 的分段方块坐标。 */
        final Map<RopeSegmentBlockEntity.PairKey, Set<BlockPos>> pairCells = new ConcurrentHashMap<>();
        /** 待自检的分段方块队列（受 this 锁保护）。 */
        final Deque<BlockPos> orphanQueue = new ArrayDeque<>();
        final Set<BlockPos> orphanQueued = new HashSet<>();

        WorldState(final World world) {
            this.worldRef = new WeakReference<>(world);
        }
    }

    private RopeSegmentManager() {
    }

    // ------------------------------------------------------------------ 对外事件

    /** 节点连接表变了（连上 / 拆链 / 读档 / 区块加载）：登记下次 tick 重算。 */
    public static void onLinksChanged(final World world, final BlockPos pos) {
        if (world == null || world.isClient || pos == null) {
            return;
        }
        final WorldState st = state(world);
        final BlockPos immutable = pos.toImmutable();
        st.nodes.add(immutable);
        st.pendingNodes.add(immutable);
    }

    /** 节点方块被拆 / BE 移除：登记重算，tick 里发现节点不在了就清掉它参与的连接。 */
    public static void onNodeRemoved(final World world, final BlockPos pos) {
        if (world == null || world.isClient || pos == null) {
            return;
        }
        final WorldState st = state(world);
        st.pendingNodes.add(pos.toImmutable());
    }

    /** 分段方块 BE 加载 / 创建（服务端）：把它的 piece 登记进连接索引 + orphan 自检队列。 */
    public static void onSegmentLoaded(final World world, final BlockPos pos,
                                       final RopeSegmentBlockEntity be) {
        if (world == null || world.isClient || pos == null || be == null) {
            return;
        }
        final WorldState st = state(world);
        final BlockPos immutable = pos.toImmutable();
        for (final RopeSegmentBlockEntity.PairKey key : be.keys()) {
            st.pairCells.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(immutable);
        }
        queueOrphan(st, immutable);
    }

    /** 分段方块 BE 被移除（服务端）：只清 orphan 队列，索引由管理器自己维护。 */
    public static void onSegmentRemoved(final World world, final BlockPos pos) {
        if (world == null || world.isClient || pos == null) {
            return;
        }
        final WorldState st = stateIfPresent(world);
        if (st == null) {
            return;
        }
        synchronized (st) {
            st.orphanQueued.remove(pos);
            st.orphanQueue.remove(pos);
        }
    }

    /** 区块加载：把路径可能经过这个区块的节点重新登记重算（补齐之前在未加载区块里跳过的格）。 */
    public static void onChunkLoad(final World world, final WorldChunk chunk) {
        if (world == null || world.isClient || chunk == null) {
            return;
        }
        final WorldState st = stateIfPresent(world);
        if (st == null || st.nodes.isEmpty()) {
            return;
        }
        final ChunkPos cp = chunk.getPos();
        for (final BlockPos node : new ArrayList<>(st.nodes)) {
            if (node == null) {
                continue;
            }
            final int nx = node.getX();
            final int nz = node.getZ();
            if ((nx >> 4) == cp.x && (nz >> 4) == cp.z) {
                st.pendingNodes.add(node.toImmutable());
                continue;
            }
            if (!chunkReady(world, node)) {
                continue;
            }
            if (!(world.getBlockEntity(node) instanceof RopeFenceBlockEntity be)) {
                continue;
            }
            for (final BlockPos peer : be.links()) {
                if (peer == null) {
                    continue;
                }
                final int minX = (Math.min(nx, peer.getX()) >> 4) - 1;
                final int maxX = (Math.max(nx, peer.getX()) >> 4) + 1;
                final int minZ = (Math.min(nz, peer.getZ()) >> 4) - 1;
                final int maxZ = (Math.max(nz, peer.getZ()) >> 4) + 1;
                if (cp.x >= minX && cp.x <= maxX && cp.z >= minZ && cp.z <= maxZ) {
                    st.pendingNodes.add(node.toImmutable());
                    break;
                }
            }
        }
    }

    /** 服务端主线程 tick（END_SERVER_TICK 调用）：处理待重算节点 + 分批自检 orphan。 */
    public static void tick() {
        final List<Map.Entry<World, WorldState>> snapshot;
        synchronized (WORLDS) {
            if (WORLDS.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(WORLDS.entrySet());
        }
        for (final Map.Entry<World, WorldState> entry : snapshot) {
            final World world = entry.getKey();
            final WorldState st = entry.getValue();
            if (world == null || world.isClient) {
                continue;
            }
            // 旧存档退出后的 ServerWorld 不要再碰：它的区块系统已停，getChunk 可能挂住导致进下一个存档卡 100%。
            if (world instanceof ServerWorld serverWorld) {
                final var srv = serverWorld.getServer();
                if (srv == null || srv.isStopped()) {
                    continue;
                }
            }
            if (!st.pendingNodes.isEmpty()) {
                for (final BlockPos node : new ArrayList<>(st.pendingNodes)) {
                    if (!st.pendingNodes.remove(node)) {
                        continue;
                    }
                    if (!chunkReady(world, node)) {
                        st.pendingNodes.add(node);
                        continue;
                    }
                    try {
                        processNode(world, st, node);
                    } catch (final Throwable t) {
                        logError("node recompute", t);
                    }
                }
            }
            int checks = 0;
            while (checks++ < ORPHAN_CHECKS_PER_TICK) {
                final BlockPos pos;
                synchronized (st) {
                    pos = st.orphanQueue.poll();
                    if (pos != null) {
                        st.orphanQueued.remove(pos);
                    }
                }
                if (pos == null) {
                    break;
                }
                if (!chunkReady(world, pos)) {
                    continue;
                }
                try {
                    checkOrphan(world, st, pos);
                } catch (final Throwable t) {
                    logError("orphan check", t);
                }
            }
        }
    }

    // ------------------------------------------------------------------ 内部：节点重算

    private static void processNode(final World world, final WorldState st, final BlockPos node) {
        final BlockState state = world.getBlockState(node);
        if (!(state.getBlock() instanceof RopeFenceBlock)
                || !(world.getBlockEntity(node) instanceof RopeFenceBlockEntity be)) {
            // 节点已经拆了 / 被换掉了：清掉它参与的所有连接（已加载区块里的分段方块）。
            st.nodes.remove(node);
            for (final RopeSegmentBlockEntity.PairKey key : new ArrayList<>(st.pairCells.keySet())) {
                if (key.contains(node)) {
                    removePair(world, st, key);
                }
            }
            return;
        }
        st.nodes.add(node.toImmutable());

        // 1) 校验这个节点参与的旧连接：链已经不在了就清掉。
        for (final RopeSegmentBlockEntity.PairKey key : new ArrayList<>(st.pairCells.keySet())) {
            if (!key.contains(node)) {
                continue;
            }
            final BlockPos a = key.first();
            final BlockPos b = key.second();
            if (!chunkReady(world, a) || !chunkReady(world, b)) {
                continue;
            }
            if (!pairAlive(world, a, b)) {
                removePair(world, st, key);
            }
        }

        // 2) 重算当前每条有效连接（只在坐标小的一端算一次，形状/参数与另一端完全一致）。
        final int rotationA = RopeFenceBlock.rotationOf(state);
        for (final RopeFenceBlockEntity.Link link : be.linkEntries()) {
            final BlockPos peer = link.pos();
            if (peer == null || peer.equals(node) || !be.hasLink(peer)) {
                continue;
            }
            if (!chunkReady(world, peer)) {
                continue;
            }
            final BlockState peerState = world.getBlockState(peer);
            if (!(peerState.getBlock() instanceof RopeFenceBlock)) {
                continue;
            }
            if (!(world.getBlockEntity(peer) instanceof RopeFenceBlockEntity back) || !back.hasLink(node)) {
                continue;
            }
            if (node.asLong() > peer.asLong()) {
                // 由坐标小的一端负责；把另一端也排进待处理，保证它加载后能补算。
                st.pendingNodes.add(peer.toImmutable());
                continue;
            }
            final int rotationB = RopeFenceBlock.rotationOf(peerState);
            final int[] pair = RopeFenceBlock.shortestPair(node, rotationA, peer, rotationB);
            final Vec3d from = RopeFenceBlock.connectorPoint(node, rotationA, pair[0]);
            final Vec3d to = RopeFenceBlock.connectorPoint(peer, rotationB, pair[1]);
            final double straight = from.distanceTo(to);
            if (straight < 1.0E-4D) {
                continue;
            }
            // 每条连接用建连时快照的下垂参数（服务端权威，写进分段方块 BE 同步给客户端）。
            final RopeConfig cfg = link.config();
            final double sagParam = Double.isFinite(cfg.sag) && cfg.sag > 0.0D ? cfg.sag : 0.0D;
            final double sag = sagParam <= 0.0D ? 0.0D : sagParam * Math.min(1.0D, straight / 4.0D);
            final Map<BlockPos, VoxelShape> cells = RopeCollision.cellsAlong(from, to, sag);
            rebuildPair(world, st, RopeSegmentBlockEntity.PairKey.of(node, peer), node, peer, cells, cfg);
        }
    }

    /** 用新的每格形状重建一根绳的分段方块：删掉不在新路径上的旧 piece，写入/更新新路径上的。 */
    private static void rebuildPair(final World world, final WorldState st,
                                    final RopeSegmentBlockEntity.PairKey key,
                                    final BlockPos a, final BlockPos b,
                                    final Map<BlockPos, VoxelShape> cells, final RopeConfig config) {
        final Set<BlockPos> target = new HashSet<>();
        for (final BlockPos cell : cells.keySet()) {
            if (cell.equals(a) || cell.equals(b)) {
                continue; // 节点格不替换
            }
            target.add(cell.toImmutable());
        }
        final Set<BlockPos> old = st.pairCells.get(key);
        if (old != null) {
            for (final BlockPos cell : new ArrayList<>(old)) {
                if (!target.contains(cell)) {
                    removePieceAt(world, st, key, cell);
                }
            }
        }
        final Set<BlockPos> placed = ConcurrentHashMap.newKeySet();
        for (final Map.Entry<BlockPos, VoxelShape> entry : cells.entrySet()) {
            final BlockPos cell = entry.getKey();
            if (cell.equals(a) || cell.equals(b)) {
                continue;
            }
            if (upsertCell(world, st, key, cell, entry.getValue(), config)) {
                placed.add(cell.toImmutable());
            } else {
                // 该格被非空气方块占了（或区块没就绪）：确保没有残留 piece。
                removePieceAt(world, st, key, cell);
            }
        }
        if (placed.isEmpty()) {
            st.pairCells.remove(key);
        } else {
            st.pairCells.put(key, placed);
        }
    }

    /** 把形状写进某格的分段方块；该格是空气就放方块，已有分段方块就更新 piece，否则跳过。 */
    private static boolean upsertCell(final World world, final WorldState st,
                                      final RopeSegmentBlockEntity.PairKey key,
                                      final BlockPos cell, final VoxelShape shape, final RopeConfig config) {
        if (!chunkReady(world, cell)) {
            return false;
        }
        final float[] boxes = RopeCollision.toBoxes(shape);
        final BlockState cur = world.getBlockState(cell);
        if (cur.getBlock() instanceof RopeSegmentBlock) {
            if (world.getBlockEntity(cell) instanceof RopeSegmentBlockEntity be) {
                if (be.putPiece(key, boxes, config)) {
                    be.syncToClient();
                }
                return true;
            }
            return false;
        }
        if (!cur.isAir()) {
            return false; // 不能覆盖现有非空气方块，跳过该格
        }
        if (!world.setBlockState(cell, RopeFenceBlocks.segmentBlock().getDefaultState(), Block.NOTIFY_ALL)) {
            return false;
        }
        if (world.getBlockEntity(cell) instanceof RopeSegmentBlockEntity be) {
            be.putPiece(key, boxes, config);
            be.syncToClient();
            return true;
        }
        return false;
    }

    private static void removePair(final World world, final WorldState st,
                                   final RopeSegmentBlockEntity.PairKey key) {
        final Set<BlockPos> cells = st.pairCells.remove(key);
        if (cells == null) {
            return;
        }
        for (final BlockPos cell : cells) {
            removeBlockPiece(world, key, cell);
        }
    }

    private static void removePieceAt(final World world, final WorldState st,
                                      final RopeSegmentBlockEntity.PairKey key, final BlockPos cell) {
        final Set<BlockPos> cells = st.pairCells.get(key);
        if (cells != null) {
            cells.remove(cell);
        }
        removeBlockPiece(world, key, cell);
    }

    private static void removeBlockPiece(final World world, final RopeSegmentBlockEntity.PairKey key,
                                         final BlockPos cell) {
        if (cell == null || !chunkReady(world, cell)) {
            return;
        }
        if (!(world.getBlockState(cell).getBlock() instanceof RopeSegmentBlock)) {
            return;
        }
        if (!(world.getBlockEntity(cell) instanceof RopeSegmentBlockEntity be)) {
            return;
        }
        if (be.removePiece(key)) {
            if (be.isEmpty()) {
                world.removeBlock(cell, false);
            } else {
                be.syncToClient();
            }
        }
    }

    // ------------------------------------------------------------------ 内部：orphan 自检

    private static void checkOrphan(final World world, final WorldState st, final BlockPos pos) {
        final BlockState state = world.getBlockState(pos);
        if (!(state.getBlock() instanceof RopeSegmentBlock)) {
            return;
        }
        if (!(world.getBlockEntity(pos) instanceof RopeSegmentBlockEntity be)) {
            return;
        }
        boolean requeue = false;
        boolean changed = false;
        for (final RopeSegmentBlockEntity.PairKey key : be.keys()) {
            final BlockPos a = key.first();
            final BlockPos b = key.second();
            if (!chunkReady(world, a) || !chunkReady(world, b)) {
                requeue = true; // 端点所在区块还没加载，下次再看
                continue;
            }
            if (pairAlive(world, a, b)) {
                continue;
            }
            if (be.removePiece(key)) {
                changed = true;
                final Set<BlockPos> cells = st.pairCells.get(key);
                if (cells != null) {
                    cells.remove(pos);
                    if (cells.isEmpty()) {
                        st.pairCells.remove(key, cells);
                    }
                }
            }
        }
        if (be.isEmpty()) {
            world.removeBlock(pos, false);
        } else if (changed) {
            be.syncToClient();
        }
        if (requeue) {
            queueOrphan(st, pos);
        }
    }

    /** 两端都还是隔离栏节点且互相有连接。调用前需保证两端区块就绪。 */
    private static boolean pairAlive(final World world, final BlockPos a, final BlockPos b) {
        final BlockState sa = world.getBlockState(a);
        final BlockState sb = world.getBlockState(b);
        if (!(sa.getBlock() instanceof RopeFenceBlock) || !(sb.getBlock() instanceof RopeFenceBlock)) {
            return false;
        }
        return world.getBlockEntity(a) instanceof RopeFenceBlockEntity ba && ba.hasLink(b)
                && world.getBlockEntity(b) instanceof RopeFenceBlockEntity bb && bb.hasLink(a);
    }

    // ------------------------------------------------------------------ 内部：工具

    private static void queueOrphan(final WorldState st, final BlockPos pos) {
        synchronized (st) {
            if (st.orphanQueued.add(pos)) {
                st.orphanQueue.add(pos);
            }
        }
    }

    private static WorldState state(final World world) {
        synchronized (WORLDS) {
            WorldState st = WORLDS.get(world);
            if (st == null) {
                st = new WorldState(world);
                WORLDS.put(world, st);
            }
            return st;
        }
    }

    private static WorldState stateIfPresent(final World world) {
        synchronized (WORLDS) {
            return WORLDS.get(world);
        }
    }

    /** 服务器停止/退出存档时清掉所有世界的管理器状态，防止旧 ServerWorld 残留被下一个存档的 tick 碰到。 */
    public static void clearAll() {
        synchronized (WORLDS) {
            WORLDS.clear();
        }
    }

    /** 区块是否已经完整加载（非阻塞，服务端只看 FULL 是否就绪）。 */
    private static boolean chunkReady(final World world, final BlockPos pos) {
        final int cx = pos.getX() >> 4;
        final int cz = pos.getZ() >> 4;
        if (world instanceof ServerWorld serverWorld) {
            return serverWorld.getChunk(cx, cz, ChunkStatus.FULL, false) != null;
        }
        return world.getChunk(cx, cz) != null;
    }

    private static void logError(final String what, final Throwable t) {
        if (!loggedError) {
            loggedError = true;
            LteLog.LOGGER.warn("[lte] rope segment manager: {} failed", what, t);
        }
    }
}
