// LTED 全局配置（权限名单 + 设备全局项）的纯数据：两端共用，不 import 任何客户端类。
package dev.js.mtrheadlight.dashboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.TicketMachineDefaults;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.network.PacketByteBuf;

/**
 * 服务端世界级配置（PersistentState {@link DashboardState} / 客户端镜像 {@link DashboardCache}）：
 *
 * <ul>
 *   <li>权限：三个范围各玩家的显式「允许 / 拒绝」覆盖 + 已知玩家表（UUID → 名字，离线也能显示）；</li>
 *   <li>紧急停车「需要 OP 权限」开关（默认关 = 所有人可操作）；</li>
 *   <li>通用设备：液体安检机全局没收名单、饮料机全局售卖预设、充电宝投掷 / 爆炸 / 租金 / 买断价。</li>
 * </ul>
 *
 * <p>覆盖语义：{@code null}（没有条目）= 用该范围的基础默认值；{@code true} = 允许；{@code false} = 拒绝。
 */
public final class DashboardSettings {

    /** 名单 / 集合条数上限（坏包兜底）。 */
    public static final int MAX_ENTRIES = 512;
    /** 玩家名长度上限。 */
    public static final int MAX_NAME = 48;

    /** 已知玩家：UUID → 名字（保持加入顺序）。 */
    private final Map<UUID, String> known = new LinkedHashMap<>();
    /** 服主（单人存档宿主 / 首位 OP4）：权限永远允许，不可被名单取消。 */
    private UUID owner;
    /** 三个范围的显式覆盖。 */
    private final Map<UUID, Boolean> psl = new LinkedHashMap<>();
    private final Map<UUID, Boolean> esb = new LinkedHashMap<>();
    private final Map<UUID, Boolean> edit = new LinkedHashMap<>();

    /** 紧急停车是否需要 OP 权限（等级 2）。默认 false = 名单制（默认允许）。 */
    private boolean esbRequireOp = false;

    /** 液体安检机全局没收名单（液体 id 字符串）；空 = 沿用每台机器自己的名单。 */
    private final Set<String> liquidConfiscate = new LinkedHashSet<>();
    /** 饮料售卖机全局售卖的预设 id；空 = 沿用每台机器自己的预设。 */
    private final Set<String> drinkPresets = new LinkedHashSet<>();

    /** 充电宝能否投掷（默认开）。 */
    private boolean powerBankThrow = true;
    /** 充电宝能否爆炸（默认关，保持原「只伤生物不炸方块」的观感为关时的旧行为）。 */
    private boolean powerBankExplode = false;
    /** 每档租金（默认 2，与 PowerBankItem.FEE_PER_PERIOD 一致）。 */
    private int feePerPeriod = 2;
    /** 买断价（默认 100，与 PowerBankItem.OVERDUE_FEE 一致）。 */
    private int buyoutFee = 100;

    /** 全局覆盖三档：关 / 开（只覆盖没单独配置过的机器）/ 强制（全部覆盖）。 */
    public static final int OVERRIDE_OFF = 0;
    public static final int OVERRIDE_OPEN = 1;
    public static final int OVERRIDE_FORCE = 2;

    public static int clampOverride(final int raw) {
        return Math.max(OVERRIDE_OFF, Math.min(OVERRIDE_FORCE, raw));
    }

    /** 三种售票机（厦门 / 福州 / 港铁）的全局覆盖档位与配置；配置 null = 用该机型默认。 */
    private final int[] ticketOverride = new int[TicketMachineDefaults.KIND_COUNT];
    private final MachineConfig[] ticketConfig = new MachineConfig[TicketMachineDefaults.KIND_COUNT];

    public DashboardSettings() {
    }

    // ------------------------------------------------------------------ 读写

    public DashboardSettings copy() {
        final DashboardSettings out = new DashboardSettings();
        out.owner = this.owner;
        out.known.putAll(this.known);
        out.psl.putAll(this.psl);
        out.esb.putAll(this.esb);
        out.edit.putAll(this.edit);
        out.esbRequireOp = this.esbRequireOp;
        out.liquidConfiscate.addAll(this.liquidConfiscate);
        out.drinkPresets.addAll(this.drinkPresets);
        out.powerBankThrow = this.powerBankThrow;
        out.powerBankExplode = this.powerBankExplode;
        out.feePerPeriod = this.feePerPeriod;
        out.buyoutFee = this.buyoutFee;
        for (int i = 0; i < TicketMachineDefaults.KIND_COUNT; i++) {
            out.ticketOverride[i] = this.ticketOverride[i];
            out.ticketConfig[i] = this.ticketConfig[i];
        }
        return out;
    }

    /** 客户端整份替换时用：保留服务端自己的已知玩家表（客户端不负责改它）。 */
    public void copyEditableFrom(final DashboardSettings other) {
        if (other == null) {
            return;
        }
        this.psl.clear();
        this.psl.putAll(other.psl);
        this.esb.clear();
        this.esb.putAll(other.esb);
        this.edit.clear();
        this.edit.putAll(other.edit);
        this.esbRequireOp = other.esbRequireOp;
        this.liquidConfiscate.clear();
        this.liquidConfiscate.addAll(other.liquidConfiscate);
        this.drinkPresets.clear();
        this.drinkPresets.addAll(other.drinkPresets);
        this.powerBankThrow = other.powerBankThrow;
        this.powerBankExplode = other.powerBankExplode;
        this.feePerPeriod = other.feePerPeriod;
        this.buyoutFee = other.buyoutFee;
        for (int i = 0; i < TicketMachineDefaults.KIND_COUNT; i++) {
            this.ticketOverride[i] = other.ticketOverride[i];
            this.ticketConfig[i] = other.ticketConfig[i];
        }
        this.clamp();
        this.pinOwner();
    }

    public void clamp() {
        this.feePerPeriod = Math.max(0, Math.min(100000, this.feePerPeriod));
        this.buyoutFee = Math.max(0, Math.min(1000000, this.buyoutFee));
        trim(this.known, MAX_ENTRIES);
        trim(this.psl, MAX_ENTRIES);
        trim(this.esb, MAX_ENTRIES);
        trim(this.edit, MAX_ENTRIES);
        while (this.liquidConfiscate.size() > MAX_ENTRIES) {
            this.liquidConfiscate.remove(this.liquidConfiscate.iterator().next());
        }
        while (this.drinkPresets.size() > MAX_ENTRIES) {
            this.drinkPresets.remove(this.drinkPresets.iterator().next());
        }
    }

    private static void trim(final Map<UUID, ?> map, final int max) {
        while (map.size() > max) {
            map.remove(map.keySet().iterator().next());
        }
    }

    // ------------------------------------------------------------------ 权限

    public Map<UUID, String> known() {
        return Collections.unmodifiableMap(this.known);
    }

    public String nameOf(final UUID uuid) {
        return uuid == null ? null : this.known.get(uuid);
    }

    /** 服主 UUID；还没确定时返回 {@code null}。 */
    public UUID owner() {
        return this.owner;
    }

    /** 设置服主：三个范围都固定为允许。 */
    public void setOwner(final UUID owner) {
        this.owner = owner;
        this.pinOwner();
    }

    /** 服主不可被拒绝：落盘 / 同步 / 复制时把服主的三个范围都钉成 true。 */
    public void pinOwner() {
        if (this.owner == null) {
            return;
        }
        this.psl.put(this.owner, Boolean.TRUE);
        this.esb.put(this.owner, Boolean.TRUE);
        this.edit.put(this.owner, Boolean.TRUE);
    }

    /** 登记一个已知玩家；返回是否发生变化。 */
    public boolean registerKnown(final UUID uuid, final String name) {
        if (uuid == null) {
            return false;
        }
        final String safe = name == null ? "?" : (name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name);
        final String old = this.known.put(uuid, safe);
        return old == null || !old.equals(safe);
    }

    public Boolean override(final DashboardScope scope, final UUID uuid) {
        if (scope == null || uuid == null) {
            return null;
        }
        return map(scope).get(uuid);
    }

    public Map<UUID, Boolean> overrides(final DashboardScope scope) {
        return Collections.unmodifiableMap(map(scope));
    }

    public void setOverride(final DashboardScope scope, final UUID uuid, final boolean allow) {
        if (scope == null || uuid == null) {
            return;
        }
        map(scope).put(uuid, Boolean.valueOf(allow));
    }

    public void clearOverride(final DashboardScope scope, final UUID uuid) {
        if (scope == null || uuid == null) {
            return;
        }
        map(scope).remove(uuid);
    }

    /** 显式覆盖优先；没有覆盖时用 {@code baseDefault}。 */
    public boolean allowed(final DashboardScope scope, final UUID uuid, final boolean baseDefault) {
        final Boolean o = override(scope, uuid);
        return o == null ? baseDefault : o.booleanValue();
    }

    /** 三个范围的显式玩家集合（同步 / 展示用）。 */
    public Set<UUID> playersIn(final DashboardScope scope) {
        return Collections.unmodifiableSet(map(scope).keySet());
    }

    private Map<UUID, Boolean> map(final DashboardScope scope) {
        return switch (scope) {
            case PSL -> this.psl;
            case ESB -> this.esb;
            case EDIT -> this.edit;
        };
    }

    public boolean esbRequireOp() {
        return this.esbRequireOp;
    }

    public void setEsbRequireOp(final boolean on) {
        this.esbRequireOp = on;
    }

    // ------------------------------------------------------------------ 设备

    public Set<String> liquidConfiscate() {
        return Collections.unmodifiableSet(this.liquidConfiscate);
    }

    public void setLiquidConfiscate(final Set<String> ids) {
        this.liquidConfiscate.clear();
        if (ids != null) {
            this.liquidConfiscate.addAll(ids);
        }
        this.clamp();
    }

    public Set<String> drinkPresets() {
        return Collections.unmodifiableSet(this.drinkPresets);
    }

    public void setDrinkPresets(final Set<String> ids) {
        this.drinkPresets.clear();
        if (ids != null) {
            this.drinkPresets.addAll(ids);
        }
        this.clamp();
    }

    public boolean powerBankThrow() {
        return this.powerBankThrow;
    }

    public void setPowerBankThrow(final boolean on) {
        this.powerBankThrow = on;
    }

    public boolean powerBankExplode() {
        return this.powerBankExplode;
    }

    public void setPowerBankExplode(final boolean on) {
        this.powerBankExplode = on;
    }

    public int feePerPeriod() {
        return this.feePerPeriod;
    }

    public void setFeePerPeriod(final int value) {
        this.feePerPeriod = Math.max(0, Math.min(100000, value));
    }

    public int buyoutFee() {
        return this.buyoutFee;
    }

    public void setBuyoutFee(final int value) {
        this.buyoutFee = Math.max(0, Math.min(1000000, value));
    }

    // ------------------------------------------------------------------ 售票机全局覆盖

    public int ticketOverride(final int kind) {
        return kind >= 0 && kind < TicketMachineDefaults.KIND_COUNT
                ? clampOverride(this.ticketOverride[kind]) : OVERRIDE_OFF;
    }

    public void setTicketOverride(final int kind, final int mode) {
        if (kind >= 0 && kind < TicketMachineDefaults.KIND_COUNT) {
            this.ticketOverride[kind] = clampOverride(mode);
        }
    }

    /** 这台机器现在会不会被全局覆盖：开 = 只盖没单独配置过的，强制 = 全盖。 */
    public boolean ticketOverridden(final int kind, final boolean configured) {
        final int mode = this.ticketOverride(kind);
        return mode == OVERRIDE_FORCE || (mode == OVERRIDE_OPEN && !configured);
    }

    /** 存档里的配置；还没编辑过返回 null（面板按机型默认打开）。 */
    public MachineConfig ticketConfig(final int kind) {
        return kind >= 0 && kind < TicketMachineDefaults.KIND_COUNT ? this.ticketConfig[kind] : null;
    }

    public void setTicketConfig(final int kind, final MachineConfig config) {
        if (kind >= 0 && kind < TicketMachineDefaults.KIND_COUNT) {
            this.ticketConfig[kind] = config == null ? null : config.normalized();
        }
    }

    /** 渲染用：这台机器被全局覆盖时返回生效配置，没被覆盖返回 null。 */
    public MachineConfig forcedTicketConfig(final int kind, final boolean configured) {
        if (!this.ticketOverridden(kind, configured)) {
            return null;
        }
        final MachineConfig cfg = this.ticketConfig[kind];
        return cfg == null ? TicketMachineDefaults.of(kind) : cfg;
    }

    // ------------------------------------------------------------------ NBT

    private static final String K_OWNER = "Owner";
    private static final String K_KNOWN = "Known";
    private static final String K_PSL = "Psl";
    private static final String K_ESB = "Esb";
    private static final String K_EDIT = "Edit";
    private static final String K_ESB_OP = "EsbRequireOp";
    private static final String K_LIQUID = "LiquidConfiscate";
    private static final String K_DRINKS = "DrinkPresets";
    private static final String K_THROW = "PowerBankThrow";
    private static final String K_EXPLODE = "PowerBankExplode";
    private static final String K_FEE = "FeePerPeriod";
    private static final String K_BUYOUT = "BuyoutFee";
    private static final String K_TICKET_FORCE = "TicketForce";
    private static final String K_TICKET_CFG = "TicketConfig";

    public void writeNbt(final NbtCompound nbt) {
        if (this.owner != null) {
            nbt.putString(K_OWNER, this.owner.toString());
        }
        final NbtCompound knownTag = new NbtCompound();
        for (final Map.Entry<UUID, String> e : this.known.entrySet()) {
            knownTag.putString(e.getKey().toString(), e.getValue() == null ? "?" : e.getValue());
        }
        nbt.put(K_KNOWN, knownTag);
        nbt.put(K_PSL, writeOverrides(this.psl));
        nbt.put(K_ESB, writeOverrides(this.esb));
        nbt.put(K_EDIT, writeOverrides(this.edit));
        nbt.putBoolean(K_ESB_OP, this.esbRequireOp);
        nbt.put(K_LIQUID, writeStrings(this.liquidConfiscate));
        nbt.put(K_DRINKS, writeStrings(this.drinkPresets));
        nbt.putBoolean(K_THROW, this.powerBankThrow);
        nbt.putBoolean(K_EXPLODE, this.powerBankExplode);
        nbt.putInt(K_FEE, this.feePerPeriod);
        nbt.putInt(K_BUYOUT, this.buyoutFee);
        final NbtCompound forceTag = new NbtCompound();
        final NbtCompound cfgTag = new NbtCompound();
        for (int i = 0; i < TicketMachineDefaults.KIND_COUNT; i++) {
            forceTag.putInt("k" + i, clampOverride(this.ticketOverride[i]));
            if (this.ticketConfig[i] != null) {
                cfgTag.put("k" + i, this.ticketConfig[i].toNbt());
            }
        }
        nbt.put(K_TICKET_FORCE, forceTag);
        nbt.put(K_TICKET_CFG, cfgTag);
    }

    public void readNbt(final NbtCompound nbt) {
        this.owner = null;
        this.known.clear();
        this.psl.clear();
        this.esb.clear();
        this.edit.clear();
        this.liquidConfiscate.clear();
        this.drinkPresets.clear();
        if (nbt == null) {
            return;
        }
        if (nbt.contains(K_OWNER)) {
            try {
                this.owner = UUID.fromString(nbt.getString(K_OWNER));
            } catch (final Throwable ignored) {
                this.owner = null;
            }
        }
        final NbtCompound knownTag = nbt.getCompound(K_KNOWN);
        for (final String key : knownTag.getKeys()) {
            try {
                this.known.put(UUID.fromString(key), knownTag.getString(key));
            } catch (final Throwable ignored) {
                // 坏条目跳过
            }
        }
        readOverrides(nbt.getCompound(K_PSL), this.psl);
        readOverrides(nbt.getCompound(K_ESB), this.esb);
        readOverrides(nbt.getCompound(K_EDIT), this.edit);
        this.esbRequireOp = nbt.getBoolean(K_ESB_OP);
        readStrings(nbt.getList(K_LIQUID, NbtElement.STRING_TYPE), this.liquidConfiscate);
        readStrings(nbt.getList(K_DRINKS, NbtElement.STRING_TYPE), this.drinkPresets);
        this.powerBankThrow = !nbt.contains(K_THROW) || nbt.getBoolean(K_THROW);
        this.powerBankExplode = nbt.getBoolean(K_EXPLODE);
        this.feePerPeriod = nbt.contains(K_FEE) ? nbt.getInt(K_FEE) : 2;
        this.buyoutFee = nbt.contains(K_BUYOUT) ? nbt.getInt(K_BUYOUT) : 100;
        final NbtCompound forceTag = nbt.getCompound(K_TICKET_FORCE);
        final NbtCompound cfgTag = nbt.getCompound(K_TICKET_CFG);
        for (int i = 0; i < TicketMachineDefaults.KIND_COUNT; i++) {
            final String key = "k" + i;
            if (forceTag.contains(key, NbtElement.NUMBER_TYPE)) {
                this.ticketOverride[i] = clampOverride(forceTag.getInt(key));
            } else {
                // 旧存档只有布尔开关：开 = 强制（旧语义就是全部覆盖）
                this.ticketOverride[i] = forceTag.getBoolean(key) ? OVERRIDE_FORCE : OVERRIDE_OFF;
            }
            this.ticketConfig[i] = cfgTag.contains(key)
                    ? MachineConfig.fromNbt(cfgTag.getCompound(key), TicketMachineDefaults.of(i).caps())
                    : null;
        }
        this.clamp();
        this.pinOwner();
    }

    private static NbtCompound writeOverrides(final Map<UUID, Boolean> map) {
        final NbtCompound out = new NbtCompound();
        for (final Map.Entry<UUID, Boolean> e : map.entrySet()) {
            out.putBoolean(e.getKey().toString(), Boolean.TRUE.equals(e.getValue()));
        }
        return out;
    }

    private static void readOverrides(final NbtCompound tag, final Map<UUID, Boolean> out) {
        for (final String key : tag.getKeys()) {
            try {
                out.put(UUID.fromString(key), Boolean.valueOf(tag.getBoolean(key)));
            } catch (final Throwable ignored) {
                // 坏条目跳过
            }
        }
    }

    private static NbtList writeStrings(final Set<String> set) {
        final NbtList list = new NbtList();
        for (final String s : set) {
            list.add(NbtString.of(s));
        }
        return list;
    }

    private static void readStrings(final NbtList list, final Set<String> out) {
        for (int i = 0; i < list.size(); i++) {
            final String s = list.getString(i);
            if (s != null && !s.isBlank()) {
                out.add(s);
            }
        }
    }

    // ------------------------------------------------------------------ 网络

    public void writeBuf(final PacketByteBuf buf) {
        buf.writeBoolean(this.owner != null);
        if (this.owner != null) {
            buf.writeUuid(this.owner);
        }
        buf.writeVarInt(this.known.size());
        for (final Map.Entry<UUID, String> e : this.known.entrySet()) {
            buf.writeUuid(e.getKey());
            buf.writeString(e.getValue() == null ? "?" : e.getValue(), MAX_NAME);
        }
        writeOverridesBuf(buf, this.psl);
        writeOverridesBuf(buf, this.esb);
        writeOverridesBuf(buf, this.edit);
        buf.writeBoolean(this.esbRequireOp);
        writeStringsBuf(buf, this.liquidConfiscate);
        writeStringsBuf(buf, this.drinkPresets);
        buf.writeBoolean(this.powerBankThrow);
        buf.writeBoolean(this.powerBankExplode);
        buf.writeVarInt(this.feePerPeriod);
        buf.writeVarInt(this.buyoutFee);
        for (int i = 0; i < TicketMachineDefaults.KIND_COUNT; i++) {
            buf.writeVarInt(clampOverride(this.ticketOverride[i]));
            buf.writeBoolean(this.ticketConfig[i] != null);
            if (this.ticketConfig[i] != null) {
                writeTicketConfig(buf, this.ticketConfig[i]);
            }
        }
    }

    public static DashboardSettings readBuf(final PacketByteBuf buf) {
        final DashboardSettings out = new DashboardSettings();
        if (buf.readBoolean()) {
            out.owner = buf.readUuid();
        }
        final int knownCount = clampCount(buf.readVarInt());
        for (int i = 0; i < knownCount; i++) {
            final UUID uuid = buf.readUuid();
            final String name = buf.readString(MAX_NAME);
            out.known.put(uuid, name);
        }
        readOverridesBuf(buf, out.psl);
        readOverridesBuf(buf, out.esb);
        readOverridesBuf(buf, out.edit);
        out.esbRequireOp = buf.readBoolean();
        readStringsBuf(buf, out.liquidConfiscate);
        readStringsBuf(buf, out.drinkPresets);
        out.powerBankThrow = buf.readBoolean();
        out.powerBankExplode = buf.readBoolean();
        out.feePerPeriod = buf.readVarInt();
        out.buyoutFee = buf.readVarInt();
        for (int i = 0; i < TicketMachineDefaults.KIND_COUNT; i++) {
            out.ticketOverride[i] = clampOverride(buf.readVarInt());
            if (buf.readBoolean()) {
                out.ticketConfig[i] = readTicketConfig(buf, TicketMachineDefaults.of(i).caps());
            } else {
                out.ticketConfig[i] = null;
            }
        }
        out.clamp();
        out.pinOwner();
        return out;
    }

    private static void writeTicketConfig(final PacketByteBuf buf, final MachineConfig cfg) {
        buf.writeVarInt(cfg.mode());
        buf.writeVarInt(cfg.colorSource());
        buf.writeInt(cfg.custom());
        buf.writeInt(cfg.line());
        buf.writeInt(cfg.textColor());
        buf.writeString(cfg.text() == null ? "" : cfg.text(), 256);
        buf.writeVarInt(cfg.displayMode());
        buf.writeVarInt(cfg.align());
        buf.writeVarInt(cfg.fitMode());
        buf.writeVarInt(cfg.caps());
        buf.writeLong(cfg.stationId());
        buf.writeInt(cfg.stationColor());
        buf.writeLong(cfg.lineId());
    }

    private static MachineConfig readTicketConfig(final PacketByteBuf buf, final int defaultCaps) {
        final int mode = buf.readVarInt();
        final int source = buf.readVarInt();
        final int custom = buf.readInt();
        final int line = buf.readInt();
        final int textColor = buf.readInt();
        final String text = buf.readString(256);
        final int display = buf.readVarInt();
        final int align = buf.readVarInt();
        final int fit = buf.readVarInt();
        final int caps = buf.readVarInt();
        final long stationId = buf.readLong();
        final int stationColor = buf.readInt();
        final long lineId = buf.readLong();
        return new MachineConfig(mode, source, custom, line, textColor, text,
                display, align, fit, caps == 0 ? defaultCaps : caps,
                stationId, stationColor, lineId).normalized();
    }

    private static int clampCount(final int raw) {
        return Math.max(0, Math.min(raw, MAX_ENTRIES));
    }

    private static void writeOverridesBuf(final PacketByteBuf buf, final Map<UUID, Boolean> map) {
        buf.writeVarInt(map.size());
        for (final Map.Entry<UUID, Boolean> e : map.entrySet()) {
            buf.writeUuid(e.getKey());
            buf.writeBoolean(Boolean.TRUE.equals(e.getValue()));
        }
    }

    private static void readOverridesBuf(final PacketByteBuf buf, final Map<UUID, Boolean> out) {
        final int count = clampCount(buf.readVarInt());
        for (int i = 0; i < count; i++) {
            final UUID uuid = buf.readUuid();
            out.put(uuid, Boolean.valueOf(buf.readBoolean()));
        }
    }

    private static void writeStringsBuf(final PacketByteBuf buf, final Set<String> set) {
        buf.writeVarInt(set.size());
        for (final String s : set) {
            buf.writeString(s, 128);
        }
    }

    private static void readStringsBuf(final PacketByteBuf buf, final Set<String> out) {
        final int count = clampCount(buf.readVarInt());
        final List<String> tmp = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            tmp.add(buf.readString(128));
        }
        for (final String s : tmp) {
            if (s != null && !s.isBlank()) {
                out.add(s);
            }
        }
    }
}
