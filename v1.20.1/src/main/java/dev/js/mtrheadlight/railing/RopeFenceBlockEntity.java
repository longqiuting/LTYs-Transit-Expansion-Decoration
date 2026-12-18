// 隔离栏（绳索柱）的方块实体：存本节点连出去的另端节点坐标 + 每条连接建连时的参数快照
// （RopeConfig：颜色 / 图标 / 图标 URL / 宽高 / 间距 / 下垂），NBT 持久化 + 同步客户端。
package dev.js.mtrheadlight.railing;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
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
import net.minecraft.world.World;

/**
 * 隔离栏节点 {@code mtrlte:rope_fence} 的方块实体。
 *
 * <h2>存什么</h2>
 * <p>「本节点连到哪些节点」的连接表 {@code Links}：每条连接 = 另端节点坐标 + 一份
 * {@link RopeConfig} <b>建连时的参数快照</b>。连接是<b>双向</b>的：A 连着 B 时 A 的表里有 B
 * （带同一份快照）、B 的表里也有 A（带同一份快照）；重复连接不会加第二遍。
 * 之后改玩家自己的当前配置（Shift+右键面板）只影响以后新建的连接，不影响已连好的绳索。
 *
 * <h2>旧存档兼容</h2>
 * <p>旧版本 {@code Links} 是 long 数组（只有坐标、没有配置）。读到旧格式时每条连接用
 * {@link RopeConfig} 的默认值（纯黑、无图标、无下垂）补一份快照，写回时自动升级成新格式。
 *
 * <h2>客户端怎么看到变化</h2>
 * <p>照 {@code ClockBlockEntity} 的三件套：{@link #markLinksChanged()} 里 {@code markDirty()} 落盘 +
 * {@code world.updateListeners(...)} 排进下一轮 flush；{@link #toUpdatePacket()} /
 * {@link #toInitialChunkDataNbt()} 两个都覆写 —— 原版默认前者返回 {@code null}（ChunkHolder 看到
 * null 就什么都不发）、后者是空 compound，不覆写的话客户端那边（渲染器读的就是客户端这份 BE）
 * 永远停在区块加载时的那一份。
 *
 * <h2>拆除清理</h2>
 * <p>{@link #unlinkAll(World)} 在方块被换掉时调用（{@code RopeFenceBlock#onStateReplaced}）：
 * 把每个另端节点表里指向本节点的坐标删掉并通知它刷新。另端所在区块没加载时跳过 ——
 * {@link RopeFenceRenderer} 画之前会核对对方的反向链，残留的旧坐标不会画出绳索。
 */
public class RopeFenceBlockEntity extends BlockEntity {

    /** NBT 键：连接表（新格式：compound 列表；旧格式：long 数组）。 */
    private static final String TAG_LINKS = "Links";
    /** 新格式每条连接：另端节点坐标（{@link BlockPos#asLong()}）。 */
    private static final String TAG_POS = "Pos";
    /** 新格式每条连接：建连时的 {@link RopeConfig} 快照。 */
    private static final String TAG_CONFIG = "Config";

    /** 一条连接：另端节点 + 建连时的参数快照（不可变地使用 copy）。 */
    public static final class Link {
        private final BlockPos pos;
        private final RopeConfig config;

        public Link(final BlockPos pos, final RopeConfig config) {
            this.pos = pos.toImmutable();
            this.config = config == null ? new RopeConfig() : config.copy();
        }

        public BlockPos pos() {
            return this.pos;
        }

        /** 参数快照副本。 */
        public RopeConfig config() {
            return this.config.copy();
        }
    }

    /** 本节点连出去的另端节点（按连接先后排列）。 */
    private final List<Link> links = new ArrayList<>();

    public RopeFenceBlockEntity(final BlockPos pos, final BlockState state) {
        // BlockItem 在物品栏 / 手持渲染时会走 createBlockEntity(pos, null)，这里兜底成空气。
        super(RopeFenceBlocks.entityType(), pos, state == null ? Blocks.AIR.getDefaultState() : state);
    }

    // ------------------------------------------------------------------ 连接表

    /** 当前连着哪些节点（坐标副本：渲染 / 遍历时不会被并发改到）。 */
    public List<BlockPos> links() {
        final List<BlockPos> out = new ArrayList<>(this.links.size());
        for (final Link link : this.links) {
            out.add(link.pos());
        }
        return out;
    }

    /** 当前所有连接条目（含各自的参数快照副本）。 */
    public List<Link> linkEntries() {
        final List<Link> out = new ArrayList<>(this.links.size());
        for (final Link link : this.links) {
            out.add(new Link(link.pos(), link.config));
        }
        return out;
    }

    public boolean hasLink(final BlockPos peer) {
        if (peer == null) {
            return false;
        }
        for (final Link link : this.links) {
            if (link.pos().equals(peer)) {
                return true;
            }
        }
        return false;
    }

    /** 某条连接建连时的参数快照（副本）；没有这条连接返回默认参数。 */
    public RopeConfig configFor(final BlockPos peer) {
        if (peer != null) {
            for (final Link link : this.links) {
                if (link.pos().equals(peer)) {
                    return link.config();
                }
            }
        }
        return new RopeConfig();
    }

    /** 加一条连接，参数用默认值；已经连过（或指向自己）返回 {@code false}。调用方负责 {@link #markLinksChanged()}。 */
    public boolean addLink(final BlockPos peer) {
        return addLink(peer, new RopeConfig());
    }

    /**
     * 加一条连接并写入建连时的参数快照（两端传同一份）。已连过 / 指向自己返回 {@code false}。
     * 调用方负责 {@link #markLinksChanged()}。
     */
    public boolean addLink(final BlockPos peer, final RopeConfig config) {
        if (peer == null || peer.equals(this.pos) || hasLink(peer)) {
            return false;
        }
        this.links.add(new Link(peer, config));
        return true;
    }

    /** 删一条连接；调用方负责 {@link #markLinksChanged()}。 */
    public boolean removeLink(final BlockPos peer) {
        if (peer == null) {
            return false;
        }
        for (int i = 0; i < this.links.size(); i++) {
            if (this.links.get(i).pos().equals(peer)) {
                this.links.remove(i);
                return true;
            }
        }
        return false;
    }

    /**
     * 本节点被拆掉时调用：把每个另端节点里的反向链删掉并通知它刷新，然后清空自己的表。
     * 只在服务端调（{@code world.isClient} 时直接返回）。
     */
    public void unlinkAll(final World world) {
        if (world == null || world.isClient || this.links.isEmpty()) {
            this.links.clear();
            return;
        }
        for (final BlockPos peer : links()) {
            if (!world.isChunkLoaded(peer.getX() >> 4, peer.getZ() >> 4)) {
                continue;
            }
            if (world.getBlockEntity(peer) instanceof RopeFenceBlockEntity other && other.removeLink(this.pos)) {
                other.markLinksChanged();
            }
        }
        this.links.clear();
    }

    /** 连接表变了：落盘 + 刷新绳索分段方块 + 通知客户端重收这一格的方块实体 NBT（只服务端做）。 */
    public void markLinksChanged() {
        this.markDirty();
        final World world = this.world;
        if (world == null) {
            return;
        }
        RopeSegmentManager.onLinksChanged(world, this.pos);
        if (world.isClient) {
            return;
        }
        final BlockState state = world.getBlockState(this.pos);
        world.updateListeners(this.pos, state, state, Block.NOTIFY_LISTENERS);
    }

    /** 区块加载 / 换世界时：按已存的连接表登记绳索分段方块重算。 */
    @Override
    public void setWorld(final World world) {
        super.setWorld(world);
        if (world != null) {
            RopeSegmentManager.onLinksChanged(world, this.pos);
        }
    }

    /** 方块实体被移除时：登记让分段方块自检移除这一端的绳索。 */
    @Override
    public void markRemoved() {
        super.markRemoved();
        final World world = this.world;
        if (world != null) {
            RopeSegmentManager.onNodeRemoved(world, this.pos);
        }
    }

    // ------------------------------------------------------------------ NBT / 同步

    @Override
    public void writeNbt(final NbtCompound nbt) {
        super.writeNbt(nbt);
        final NbtList list = new NbtList();
        for (final Link link : this.links) {
            final NbtCompound child = new NbtCompound();
            child.putLong(TAG_POS, link.pos().asLong());
            final NbtCompound cfg = new NbtCompound();
            link.config.writeNbt(cfg);
            child.put(TAG_CONFIG, cfg);
            list.add(child);
        }
        nbt.put(TAG_LINKS, list);
    }

    @Override
    public void readNbt(final NbtCompound nbt) {
        super.readNbt(nbt);
        this.links.clear();
        if (nbt.contains(TAG_LINKS, NbtElement.LONG_ARRAY_TYPE)) {
            // 旧存档：只有 long 数组坐标，没有建连参数 → 用默认配置（纯黑 / 无图标 / 无下垂）。
            for (final long packed : nbt.getLongArray(TAG_LINKS)) {
                this.links.add(new Link(BlockPos.fromLong(packed), new RopeConfig()));
            }
        } else {
            final NbtList list = nbt.getList(TAG_LINKS, NbtElement.COMPOUND_TYPE);
            for (int i = 0; i < list.size(); i++) {
                final NbtCompound child = list.getCompound(i);
                final BlockPos peer = BlockPos.fromLong(child.getLong(TAG_POS));
                final RopeConfig cfg = child.contains(TAG_CONFIG, NbtElement.COMPOUND_TYPE)
                        ? RopeConfig.readNbt(child.getCompound(TAG_CONFIG))
                        : new RopeConfig();
                this.links.add(new Link(peer, cfg));
            }
        }
        // 客户端收包 / 服务端读档后按新连接表重算绳索分段方块（world 还没挂上时交给 setWorld）。
        if (this.world != null) {
            RopeSegmentManager.onLinksChanged(this.world, this.pos);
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
