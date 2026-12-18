// 隔离栏绳索分段方块 mtrlte:rope_segment 的方块实体：存本格里每一根经过的绳索（两端节点坐标 +
// 该连接建连时的参数快照 + 本格局部碰撞/框选盒子的扁平数组）。NBT 持久化 + 同步客户端；
// 方块 getCollisionShape / getOutlineShape 直接读这里的形状，两端一致所以不会反弹。
package dev.js.mtrheadlight.railing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.World;

/**
 * 绳索分段方块 {@code mtrlte:rope_segment} 的方块实体。
 *
 * <p>一格可能被多根绳索经过（交叉），所以按「两端节点坐标对」存多条 piece，每条带自己的盒子
 * 列表与建连参数快照。渲染仍然走 {@link RopeFenceRenderer}（节点 BE 里也有同一份参数），
 * 这里存参数快照是为了两端数据自洽、以后扩展。
 */
public class RopeSegmentBlockEntity extends BlockEntity {

    /** NBT 键：piece 列表。 */
    private static final String TAG_ROPES = "Ropes";
    private static final String TAG_A = "A";
    private static final String TAG_B = "B";
    private static final String TAG_BOXES = "Boxes";
    private static final String TAG_CONFIG = "Config";

    /** 一根绳索（按两端坐标归一化 a &lt; b 作为 key）。 */
    public record PairKey(long a, long b) {
        public static PairKey of(final BlockPos x, final BlockPos y) {
            final long lx = x.asLong();
            final long ly = y.asLong();
            return lx <= ly ? new PairKey(lx, ly) : new PairKey(ly, lx);
        }

        public boolean contains(final BlockPos pos) {
            final long l = pos.asLong();
            return this.a == l || this.b == l;
        }

        public BlockPos first() {
            return BlockPos.fromLong(this.a);
        }

        public BlockPos second() {
            return BlockPos.fromLong(this.b);
        }
    }

    /** 一条 piece：本格属于某根绳的局部盒子 + 该绳参数快照。 */
    public static final class Piece {
        final float[] boxes;
        final RopeConfig config;

        Piece(final float[] boxes, final RopeConfig config) {
            this.boxes = boxes == null ? new float[0] : boxes;
            this.config = config == null ? new RopeConfig() : config.copy();
        }
    }

    private final Map<PairKey, Piece> pieces = new LinkedHashMap<>();
    private VoxelShape shape = VoxelShapes.empty();
    private VoxelShape collisionShape = VoxelShapes.empty();
    private boolean shapeDirty = true;

    public RopeSegmentBlockEntity(final BlockPos pos, final BlockState state) {
        super(RopeFenceBlocks.segmentEntityType(), pos, state == null ? Blocks.AIR.getDefaultState() : state);
    }

    // ------------------------------------------------------------------ 形状 / piece 操作（同步）

    /** 本格最终的碰撞/框选形状（服务端写入，客户端收包后同样能取到）。 */
    public synchronized VoxelShape shape() {
        if (this.shapeDirty) {
            VoxelShape out = VoxelShapes.empty();
            VoxelShape col = VoxelShapes.empty();
            for (final Piece piece : this.pieces.values()) {
                out = VoxelShapes.union(out, RopeCollision.fromBoxes(piece.boxes));
                // 碰撞箱：只把每盒的顶抬到本格局部 y=0.5（即地面以上 1.5 格），玩家跳不过去；框选线仍用原 shape。
                for (int i = 0; i + 5 < piece.boxes.length; i += 6) {
                    final float y0 = piece.boxes[i + 1];
                    final float y1 = Math.max(piece.boxes[i + 4], 0.5F);
                    col = VoxelShapes.union(col, VoxelShapes.cuboid(
                            piece.boxes[i], y0, piece.boxes[i + 2],
                            piece.boxes[i + 3], y1, piece.boxes[i + 5]));
                }
            }
            this.shape = out;
            this.collisionShape = col;
            this.shapeDirty = false;
        }
        return this.shape;
    }

    /** 碰撞用形状：在框选形状基础上把顶部抬高到局部 y=0.5（跳不过去）。 */
    public synchronized VoxelShape collisionShape() {
        shape();
        return this.collisionShape;
    }

    /** 写入 / 更新一条 piece；盒子或参数没变返回 {@code false}（不触发同步）。 */
    public synchronized boolean putPiece(final PairKey key, final float[] boxes, final RopeConfig config) {
        final float[] nextBoxes = boxes == null ? new float[0] : boxes;
        final RopeConfig nextConfig = config == null ? new RopeConfig() : config.copy();
        final Piece old = this.pieces.get(key);
        if (old != null && Arrays.equals(old.boxes, nextBoxes) && sameConfig(old.config, nextConfig)) {
            return false;
        }
        this.pieces.put(key, new Piece(nextBoxes, nextConfig));
        this.shapeDirty = true;
        return true;
    }

    /** 删一条 piece；没有返回 {@code false}。 */
    public synchronized boolean removePiece(final PairKey key) {
        if (this.pieces.remove(key) != null) {
            this.shapeDirty = true;
            return true;
        }
        return false;
    }

    public synchronized boolean isEmpty() {
        return this.pieces.isEmpty();
    }

    public synchronized List<PairKey> keys() {
        return new ArrayList<>(this.pieces.keySet());
    }

    public synchronized RopeConfig configOf(final PairKey key) {
        final Piece piece = this.pieces.get(key);
        return piece == null ? new RopeConfig() : piece.config.copy();
    }

    /** 落盘 + 把这一格 BE 的新 NBT 推给客户端（服务端调用）。 */
    public void syncToClient() {
        this.markDirty();
        final World world = this.world;
        if (world == null || world.isClient) {
            return;
        }
        if (world instanceof net.minecraft.server.world.ServerWorld serverWorld) {
            // updateListeners 在方块状态不变时不会把 BE NBT 推给客户端；用 markForUpdate 直接发 BE 更新。
            serverWorld.getChunkManager().markForUpdate(this.pos);
        } else {
            final BlockState state = world.getBlockState(this.pos);
            world.updateListeners(this.pos, state, state, net.minecraft.block.Block.NOTIFY_LISTENERS);
        }
    }

    private static boolean sameConfig(final RopeConfig x, final RopeConfig y) {
        return x != null && y != null
                && x.color == y.color
                && Double.compare(x.iconWidth, y.iconWidth) == 0
                && Double.compare(x.iconHeight, y.iconHeight) == 0
                && Double.compare(x.spacing, y.spacing) == 0
                && Double.compare(x.sag, y.sag) == 0
                && x.lockAspect == y.lockAspect
                && (x.icon == null ? "" : x.icon).equals(y.icon == null ? "" : y.icon)
                && (x.iconUrl == null ? "" : x.iconUrl).equals(y.iconUrl == null ? "" : y.iconUrl);
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    public void setWorld(final World world) {
        super.setWorld(world);
        if (world != null && !world.isClient) {
            RopeSegmentManager.onSegmentLoaded(world, this.pos, this);
        }
    }

    @Override
    public void markRemoved() {
        super.markRemoved();
        final World world = this.world;
        if (world != null && !world.isClient) {
            RopeSegmentManager.onSegmentRemoved(world, this.pos);
        }
    }

    // ------------------------------------------------------------------ NBT / 同步

    /** 1.20.1 的 NbtCompound 没有 float 数组，用 float 列表存（每 6 个一个盒子）。 */
    private static NbtList floatsToList(final float[] values) {
        final NbtList list = new NbtList();
        if (values != null) {
            for (final float value : values) {
                list.add(net.minecraft.nbt.NbtFloat.of(value));
            }
        }
        return list;
    }

    private static float[] listToFloats(final NbtList list) {
        if (list == null || list.isEmpty()) {
            return new float[0];
        }
        final float[] out = new float[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.getFloat(i);
        }
        return out;
    }

    @Override
    public void writeNbt(final NbtCompound nbt) {
        super.writeNbt(nbt);
        final NbtList list = new NbtList();
        synchronized (this) {
            for (final Map.Entry<PairKey, Piece> entry : this.pieces.entrySet()) {
                final NbtCompound child = new NbtCompound();
                child.putLong(TAG_A, entry.getKey().a());
                child.putLong(TAG_B, entry.getKey().b());
                child.put(TAG_BOXES, floatsToList(entry.getValue().boxes));
                final NbtCompound cfg = new NbtCompound();
                entry.getValue().config.writeNbt(cfg);
                child.put(TAG_CONFIG, cfg);
                list.add(child);
            }
        }
        nbt.put(TAG_ROPES, list);
    }

    @Override
    public void readNbt(final NbtCompound nbt) {
        super.readNbt(nbt);
        synchronized (this) {
            this.pieces.clear();
            final NbtList list = nbt.getList(TAG_ROPES, NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++) {
                final NbtCompound child = list.getCompound(i);
                final PairKey key = new PairKey(child.getLong(TAG_A), child.getLong(TAG_B));
                final float[] boxes = listToFloats(child.getList(TAG_BOXES, NbtElement.FLOAT_TYPE));
                final RopeConfig cfg = child.contains(TAG_CONFIG, NbtElement.COMPOUND_TYPE)
                        ? RopeConfig.readNbt(child.getCompound(TAG_CONFIG))
                        : new RopeConfig();
                this.pieces.put(key, new Piece(boxes, cfg));
            }
            this.shapeDirty = true;
        }
        if (this.world != null && !this.world.isClient) {
            RopeSegmentManager.onSegmentLoaded(this.world, this.pos, this);
        }
    }

    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return this.createNbt();
    }

    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }
}
