// 「厦门地铁资料取阅栏」的方块实体：上下两半各一个，各自存这份单块文案（刷子右键配置）。
package dev.js.mtrheadlight.xiamen.access;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardSettings;
import dev.js.mtrheadlight.xiamen.machine.XiamenMachineBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.BlockEntityUpdateS2CPacket;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 「厦门地铁资料取阅栏」的方块实体。
 *
 * <h2>存什么</h2>
 * <ul>
 *   <li>{@link #text()}：<b>这一块自己的文案</b>（刷子右键打开的编辑界面临时改的就是它，
 *       最多 {@link DashboardSettings#MAX_ACCESS_TEXT} 字，可多行）；没单独配置过是空串；</li>
 *   <li>{@link #configured()}：有没有被玩家用刷子单独保存过（和售票机 / 时钟同一个
 *       「单块配置」惯例，写进 NBT）。</li>
 * </ul>
 *
 * <h2>上下两半同一份</h2>
 * <p>取阅栏是两格高、上下各一个方块实体。保存时把同一份文案抄到另一半（和
 * {@code XiamenTicketMachineBlockEntity} 一样），这样刷子点上半还是下半打开的
 * 都是同一份配置，右键取书也永远读到同一份。
 *
 * <h2>拆 / 放</h2>
 * <p>配置只存在方块实体的 NBT 里；拆掉按 {@code XiamenMachineBlock#onBreak} 的惯例掉
 * <b>1 个不带 NBT 的整机物品</b>（和售票机 / 时钟一致，掉落不保留文案），重新放下是全新的一块；
 * 被爆炸摧毁走 {@code XiamenMachineBlock#onDestroyedByExplosion} 也掉 1 个整机（不双掉）。
 *
 * <h2>同步</h2>
 * <p>服务端权威：保存只走 {@link InformationAccessNet} 的 C2S 包，由服务端写进这里，
 * 再 {@code markDirty()} + {@link #toUpdatePacket()} / {@link #toInitialChunkDataNbt()} +
 * {@link InformationAccessNet#sendConfig} 推给客户端；客户端那份只由
 * {@link #applyClientConfig} 写（不落盘、不回推）。
 *
 * <p>朝向与上下半都在 {@code BlockState}（{@code facing} / {@code half}）上，渲染器每次从世界现读
 * （几何是 {@link InformationAccessRenderer} 运行时画的，这个实体同时是 BER 的锚点）。
 * 构造器容忍 {@code null} BlockState（{@code BlockItem} 在物品栏里也会问一次）。
 */
public class InformationAccessBlockEntity extends BlockEntity {

    private static final String TAG_TEXT = "Text";
    private static final String TAG_CONFIGURED = "Configured";

    /** 这一块自己的文案（没配置过 = 空串）。 */
    private String text = "";

    /** 有没有被玩家用刷子单独保存过（和售票机 / 时钟同一个单块配置标志）。 */
    private boolean configured;

    public InformationAccessBlockEntity(final BlockPos pos, final BlockState state) {
        super(InformationAccessObjects.blockEntityType(), pos, state == null ? Blocks.AIR.getDefaultState() : state);
    }

    // ------------------------------------------------------------------ 读

    /** 这一块自己的文案（{@code null} → 空串，永远不超过 {@link DashboardSettings#MAX_ACCESS_TEXT}）。 */
    public String text() {
        return this.text == null ? "" : this.text;
    }

    /** 有没有被玩家单独保存过配置。 */
    public boolean configured() {
        return this.configured;
    }

    // ------------------------------------------------------------------ 写

    /**
     * 服务端：刷子界面保存——写入这一块，并把上下两半同步成同一份，再推给看得见的客户端。
     *
     * @param raw 界面里编辑后的整段文案（{@code null} 当空串；超长按上限截断）
     */
    public void applyConfig(final String raw) {
        final String safe = DashboardSettings.clampAccessText(raw);
        this.text = safe;
        this.configured = true;
        if (this.world == null || this.world.isClient) {
            return;
        }
        final InformationAccessBlockEntity other = this.partner();
        if (other != null && other != this) {
            other.text = safe;
            other.configured = true;
            other.markDirty();
            other.syncToClients();
        }
        this.markDirty();
        this.syncToClients();
    }

    /**
     * 客户端专用：把服务端推来的文案写进客户端这一份方块实体。
     * 不 {@code markDirty()}、不回推（否则两端互相刷包）。
     */
    public void applyClientConfig(final String raw, final boolean configured) {
        this.text = DashboardSettings.clampAccessText(raw);
        this.configured = configured;
    }

    /** 同一台机器的另一半方块实体（上 / 下互找；找不到返回 {@code null}）。 */
    @Nullable
    private InformationAccessBlockEntity partner() {
        if (this.world == null) {
            return null;
        }
        final BlockState state = this.getCachedState();
        if (!state.contains(XiamenMachineBlock.HALF)) {
            return null;
        }
        final BlockPos otherPos = state.get(XiamenMachineBlock.HALF) == DoubleBlockHalf.UPPER
                ? this.pos.down() : this.pos.up();
        return this.world.getBlockEntity(otherPos) instanceof final InformationAccessBlockEntity other
                && other != this ? other : null;
    }

    /**
     * 把「这一格的数据变了」通知给看得见它的客户端：原版 {@code updateListeners} 路径
     * （走 {@link #toUpdatePacket()} / {@link #toInitialChunkDataNbt()}）外加直接推一份
     * （{@link InformationAccessNet#sendConfig}，不等 flush）。只发服务端。
     */
    private void syncToClients() {
        final World world = this.world;
        if (world == null || world.isClient) {
            return;
        }
        try {
            final BlockState state = world.getBlockState(this.pos);
            world.updateListeners(this.pos, state, state, Block.NOTIFY_LISTENERS);
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] information access at {} could not refresh listeners", this.pos, t);
        }
        try {
            InformationAccessNet.sendConfig(world, this.pos, this.text(), this.configured);
        } catch (final Throwable t) {
            LteLog.LOGGER.debug("[lte] information access at {} could not push its text", this.pos, t);
        }
    }

    // ------------------------------------------------------------------ NBT

    @Override
    public void readNbt(final NbtCompound nbt) {
        super.readNbt(nbt);
        this.text = nbt.contains(TAG_TEXT, NbtElement.STRING_TYPE)
                ? DashboardSettings.clampAccessText(nbt.getString(TAG_TEXT)) : "";
        this.configured = nbt.getBoolean(TAG_CONFIGURED);
    }

    @Override
    public void writeNbt(final NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putString(TAG_TEXT, this.text());
        nbt.putBoolean(TAG_CONFIGURED, this.configured);
    }

    /**
     * 配置变了要发给客户端的那一份。{@code BlockEntity#toUpdatePacket()} 的默认实现是
     * {@code null}（什么都不发），所以这里必须覆写，否则 {@code updateListeners} 推不过去。
     */
    @Nullable
    @Override
    public Packet<ClientPlayPacketListener> toUpdatePacket() {
        return BlockEntityUpdateS2CPacket.create(this);
    }

    /** 客户端区块数据里的那一份（默认是空 compound；不覆写的话进服读不到文案）。 */
    @Override
    public NbtCompound toInitialChunkDataNbt() {
        return this.createNbt();
    }
}
