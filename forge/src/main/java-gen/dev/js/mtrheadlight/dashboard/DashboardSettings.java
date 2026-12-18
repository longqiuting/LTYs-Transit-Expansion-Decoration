package dev.js.mtrheadlight.dashboard;

import dev.js.mtrheadlight.machine.MachineConfig;
import dev.js.mtrheadlight.machine.TicketMachineDefaults;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;

public final class DashboardSettings {
   public static final int MAX_ENTRIES = 512;
   public static final int MAX_NAME = 48;
   private final Map<UUID, String> known = new LinkedHashMap();
   private UUID owner;
   private final Map<UUID, Boolean> psl = new LinkedHashMap();
   private final Map<UUID, Boolean> esb = new LinkedHashMap();
   private final Map<UUID, Boolean> edit = new LinkedHashMap();
   private boolean esbRequireOp = false;
   private final Set<String> liquidConfiscate = new LinkedHashSet();
   private final Set<String> drinkPresets = new LinkedHashSet();
   private boolean powerBankThrow = true;
   private boolean powerBankExplode = false;
   private int feePerPeriod = 2;
   private int buyoutFee = 100;
   public static final int OVERRIDE_OFF = 0;
   public static final int OVERRIDE_OPEN = 1;
   public static final int OVERRIDE_FORCE = 2;
   private final int[] ticketOverride = new int[3];
   private final MachineConfig[] ticketConfig = new MachineConfig[3];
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

   public static int clampOverride(int raw) {
      return Math.max(0, Math.min(2, raw));
   }

   public DashboardSettings copy() {
      DashboardSettings out = new DashboardSettings();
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

      for(int i = 0; i < 3; ++i) {
         out.ticketOverride[i] = this.ticketOverride[i];
         out.ticketConfig[i] = this.ticketConfig[i];
      }

      return out;
   }

   public void copyEditableFrom(DashboardSettings other) {
      if (other != null) {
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

         for(int i = 0; i < 3; ++i) {
            this.ticketOverride[i] = other.ticketOverride[i];
            this.ticketConfig[i] = other.ticketConfig[i];
         }

         this.clamp();
         this.pinOwner();
      }
   }

   public void clamp() {
      this.feePerPeriod = Math.max(0, Math.min(100000, this.feePerPeriod));
      this.buyoutFee = Math.max(0, Math.min(1000000, this.buyoutFee));
      trim(this.known, 512);
      trim(this.psl, 512);
      trim(this.esb, 512);
      trim(this.edit, 512);

      while(this.liquidConfiscate.size() > 512) {
         this.liquidConfiscate.remove(this.liquidConfiscate.iterator().next());
      }

      while(this.drinkPresets.size() > 512) {
         this.drinkPresets.remove(this.drinkPresets.iterator().next());
      }

   }

   private static void trim(Map<UUID, ?> map, int max) {
      while(map.size() > max) {
         map.remove(map.keySet().iterator().next());
      }

   }

   public Map<UUID, String> known() {
      return Collections.unmodifiableMap(this.known);
   }

   public String nameOf(UUID uuid) {
      return uuid == null ? null : (String)this.known.get(uuid);
   }

   public UUID owner() {
      return this.owner;
   }

   public void setOwner(UUID owner) {
      this.owner = owner;
      this.pinOwner();
   }

   public void pinOwner() {
      if (this.owner != null) {
         this.psl.put(this.owner, Boolean.TRUE);
         this.esb.put(this.owner, Boolean.TRUE);
         this.edit.put(this.owner, Boolean.TRUE);
      }
   }

   public boolean registerKnown(UUID uuid, String name) {
      if (uuid == null) {
         return false;
      } else {
         String safe = name == null ? "?" : (name.length() > 48 ? name.substring(0, 48) : name);
         String old = (String)this.known.put(uuid, safe);
         return old == null || !old.equals(safe);
      }
   }

   public Boolean override(DashboardScope scope, UUID uuid) {
      return scope != null && uuid != null ? (Boolean)this.map(scope).get(uuid) : null;
   }

   public Map<UUID, Boolean> overrides(DashboardScope scope) {
      return Collections.unmodifiableMap(this.map(scope));
   }

   public void setOverride(DashboardScope scope, UUID uuid, boolean allow) {
      if (scope != null && uuid != null) {
         this.map(scope).put(uuid, allow);
      }
   }

   public void clearOverride(DashboardScope scope, UUID uuid) {
      if (scope != null && uuid != null) {
         this.map(scope).remove(uuid);
      }
   }

   public boolean allowed(DashboardScope scope, UUID uuid, boolean baseDefault) {
      Boolean o = this.override(scope, uuid);
      return o == null ? baseDefault : o;
   }

   public Set<UUID> playersIn(DashboardScope scope) {
      return Collections.unmodifiableSet(this.map(scope).keySet());
   }

   private Map<UUID, Boolean> map(DashboardScope scope) {
      Map var10000;
      switch(scope) {
      case PSL:
         var10000 = this.psl;
         break;
      case ESB:
         var10000 = this.esb;
         break;
      case EDIT:
         var10000 = this.edit;
         break;
      default:
         throw new IncompatibleClassChangeError();
      }

      return var10000;
   }

   public boolean esbRequireOp() {
      return this.esbRequireOp;
   }

   public void setEsbRequireOp(boolean on) {
      this.esbRequireOp = on;
   }

   public Set<String> liquidConfiscate() {
      return Collections.unmodifiableSet(this.liquidConfiscate);
   }

   public void setLiquidConfiscate(Set<String> ids) {
      this.liquidConfiscate.clear();
      if (ids != null) {
         this.liquidConfiscate.addAll(ids);
      }

      this.clamp();
   }

   public Set<String> drinkPresets() {
      return Collections.unmodifiableSet(this.drinkPresets);
   }

   public void setDrinkPresets(Set<String> ids) {
      this.drinkPresets.clear();
      if (ids != null) {
         this.drinkPresets.addAll(ids);
      }

      this.clamp();
   }

   public boolean powerBankThrow() {
      return this.powerBankThrow;
   }

   public void setPowerBankThrow(boolean on) {
      this.powerBankThrow = on;
   }

   public boolean powerBankExplode() {
      return this.powerBankExplode;
   }

   public void setPowerBankExplode(boolean on) {
      this.powerBankExplode = on;
   }

   public int feePerPeriod() {
      return this.feePerPeriod;
   }

   public void setFeePerPeriod(int value) {
      this.feePerPeriod = Math.max(0, Math.min(100000, value));
   }

   public int buyoutFee() {
      return this.buyoutFee;
   }

   public void setBuyoutFee(int value) {
      this.buyoutFee = Math.max(0, Math.min(1000000, value));
   }

   public int ticketOverride(int kind) {
      return kind >= 0 && kind < 3 ? clampOverride(this.ticketOverride[kind]) : 0;
   }

   public void setTicketOverride(int kind, int mode) {
      if (kind >= 0 && kind < 3) {
         this.ticketOverride[kind] = clampOverride(mode);
      }

   }

   public boolean ticketOverridden(int kind, boolean configured) {
      int mode = this.ticketOverride(kind);
      return mode == 2 || mode == 1 && !configured;
   }

   public MachineConfig ticketConfig(int kind) {
      return kind >= 0 && kind < 3 ? this.ticketConfig[kind] : null;
   }

   public void setTicketConfig(int kind, MachineConfig config) {
      if (kind >= 0 && kind < 3) {
         this.ticketConfig[kind] = config == null ? null : config.normalized();
      }

   }

   public MachineConfig forcedTicketConfig(int kind, boolean configured) {
      if (!this.ticketOverridden(kind, configured)) {
         return null;
      } else {
         MachineConfig cfg = this.ticketConfig[kind];
         return cfg == null ? TicketMachineDefaults.of(kind) : cfg;
      }
   }

   public void writeNbt(CompoundTag nbt) {
      if (this.owner != null) {
         nbt.putString("Owner", this.owner.toString());
      }

      CompoundTag knownTag = new CompoundTag();

      for(Entry<UUID, String> e : this.known.entrySet()) {
         knownTag.putString(((UUID)e.getKey()).toString(), e.getValue() == null ? "?" : (String)e.getValue());
      }

      nbt.put("Known", knownTag);
      nbt.put("Psl", writeOverrides(this.psl));
      nbt.put("Esb", writeOverrides(this.esb));
      nbt.put("Edit", writeOverrides(this.edit));
      nbt.putBoolean("EsbRequireOp", this.esbRequireOp);
      nbt.put("LiquidConfiscate", writeStrings(this.liquidConfiscate));
      nbt.put("DrinkPresets", writeStrings(this.drinkPresets));
      nbt.putBoolean("PowerBankThrow", this.powerBankThrow);
      nbt.putBoolean("PowerBankExplode", this.powerBankExplode);
      nbt.putInt("FeePerPeriod", this.feePerPeriod);
      nbt.putInt("BuyoutFee", this.buyoutFee);
      CompoundTag forceTag = new CompoundTag();
      CompoundTag cfgTag = new CompoundTag();

      for(int i = 0; i < 3; ++i) {
         forceTag.putInt("k" + i, clampOverride(this.ticketOverride[i]));
         if (this.ticketConfig[i] != null) {
            cfgTag.put("k" + i, this.ticketConfig[i].toNbt());
         }
      }

      nbt.put("TicketForce", forceTag);
      nbt.put("TicketConfig", cfgTag);
   }

   public void readNbt(CompoundTag nbt) {
      this.owner = null;
      this.known.clear();
      this.psl.clear();
      this.esb.clear();
      this.edit.clear();
      this.liquidConfiscate.clear();
      this.drinkPresets.clear();
      if (nbt != null) {
         if (nbt.contains("Owner")) {
            try {
               this.owner = UUID.fromString(nbt.getString("Owner"));
            } catch (Throwable var8) {
               this.owner = null;
            }
         }

         CompoundTag knownTag = nbt.getCompound("Known");

         for(String key : knownTag.getAllKeys()) {
            try {
               this.known.put(UUID.fromString(key), knownTag.getString(key));
            } catch (Throwable var7) {
            }
         }

         readOverrides(nbt.getCompound("Psl"), this.psl);
         readOverrides(nbt.getCompound("Esb"), this.esb);
         readOverrides(nbt.getCompound("Edit"), this.edit);
         this.esbRequireOp = nbt.getBoolean("EsbRequireOp");
         readStrings(nbt.getList("LiquidConfiscate", 8), this.liquidConfiscate);
         readStrings(nbt.getList("DrinkPresets", 8), this.drinkPresets);
         this.powerBankThrow = !nbt.contains("PowerBankThrow") || nbt.getBoolean("PowerBankThrow");
         this.powerBankExplode = nbt.getBoolean("PowerBankExplode");
         this.feePerPeriod = nbt.contains("FeePerPeriod") ? nbt.getInt("FeePerPeriod") : 2;
         this.buyoutFee = nbt.contains("BuyoutFee") ? nbt.getInt("BuyoutFee") : 100;
         CompoundTag forceTag = nbt.getCompound("TicketForce");
         CompoundTag cfgTag = nbt.getCompound("TicketConfig");

         for(int i = 0; i < 3; ++i) {
            String key = "k" + i;
            if (forceTag.contains(key, 99)) {
               this.ticketOverride[i] = clampOverride(forceTag.getInt(key));
            } else {
               this.ticketOverride[i] = forceTag.getBoolean(key) ? 2 : 0;
            }

            this.ticketConfig[i] = cfgTag.contains(key) ? MachineConfig.fromNbt(cfgTag.getCompound(key), TicketMachineDefaults.of(i).caps()) : null;
         }

         this.clamp();
         this.pinOwner();
      }
   }

   private static CompoundTag writeOverrides(Map<UUID, Boolean> map) {
      CompoundTag out = new CompoundTag();

      for(Entry<UUID, Boolean> e : map.entrySet()) {
         out.putBoolean(((UUID)e.getKey()).toString(), Boolean.TRUE.equals(e.getValue()));
      }

      return out;
   }

   private static void readOverrides(CompoundTag tag, Map<UUID, Boolean> out) {
      for(String key : tag.getAllKeys()) {
         try {
            out.put(UUID.fromString(key), tag.getBoolean(key));
         } catch (Throwable var5) {
         }
      }

   }

   private static ListTag writeStrings(Set<String> set) {
      ListTag list = new ListTag();

      for(String s : set) {
         list.add(StringTag.valueOf(s));
      }

      return list;
   }

   private static void readStrings(ListTag list, Set<String> out) {
      for(int i = 0; i < list.size(); ++i) {
         String s = list.getString(i);
         if (s != null && !s.isBlank()) {
            out.add(s);
         }
      }

   }

   public void writeBuf(FriendlyByteBuf buf) {
      buf.writeBoolean(this.owner != null);
      if (this.owner != null) {
         buf.writeUUID(this.owner);
      }

      buf.writeVarInt(this.known.size());

      for(Entry<UUID, String> e : this.known.entrySet()) {
         buf.writeUUID((UUID)e.getKey());
         buf.writeUtf(e.getValue() == null ? "?" : (String)e.getValue(), 48);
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

      for(int i = 0; i < 3; ++i) {
         buf.writeVarInt(clampOverride(this.ticketOverride[i]));
         buf.writeBoolean(this.ticketConfig[i] != null);
         if (this.ticketConfig[i] != null) {
            writeTicketConfig(buf, this.ticketConfig[i]);
         }
      }

   }

   public static DashboardSettings readBuf(FriendlyByteBuf buf) {
      DashboardSettings out = new DashboardSettings();
      if (buf.readBoolean()) {
         out.owner = buf.readUUID();
      }

      int knownCount = clampCount(buf.readVarInt());

      for(int i = 0; i < knownCount; ++i) {
         UUID uuid = buf.readUUID();
         String name = buf.readUtf(48);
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

      for(int i = 0; i < 3; ++i) {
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

   private static void writeTicketConfig(FriendlyByteBuf buf, MachineConfig cfg) {
      buf.writeVarInt(cfg.mode());
      buf.writeVarInt(cfg.colorSource());
      buf.writeInt(cfg.custom());
      buf.writeInt(cfg.line());
      buf.writeInt(cfg.textColor());
      buf.writeUtf(cfg.text() == null ? "" : cfg.text(), 256);
      buf.writeVarInt(cfg.displayMode());
      buf.writeVarInt(cfg.align());
      buf.writeVarInt(cfg.fitMode());
      buf.writeVarInt(cfg.caps());
      buf.writeLong(cfg.stationId());
      buf.writeInt(cfg.stationColor());
      buf.writeLong(cfg.lineId());
   }

   private static MachineConfig readTicketConfig(FriendlyByteBuf buf, int defaultCaps) {
      int mode = buf.readVarInt();
      int source = buf.readVarInt();
      int custom = buf.readInt();
      int line = buf.readInt();
      int textColor = buf.readInt();
      String text = buf.readUtf(256);
      int display = buf.readVarInt();
      int align = buf.readVarInt();
      int fit = buf.readVarInt();
      int caps = buf.readVarInt();
      long stationId = buf.readLong();
      int stationColor = buf.readInt();
      long lineId = buf.readLong();
      return (new MachineConfig(mode, source, custom, line, textColor, text, display, align, fit, caps == 0 ? defaultCaps : caps, stationId, stationColor, lineId)).normalized();
   }

   private static int clampCount(int raw) {
      return Math.max(0, Math.min(raw, 512));
   }

   private static void writeOverridesBuf(FriendlyByteBuf buf, Map<UUID, Boolean> map) {
      buf.writeVarInt(map.size());

      for(Entry<UUID, Boolean> e : map.entrySet()) {
         buf.writeUUID((UUID)e.getKey());
         buf.writeBoolean(Boolean.TRUE.equals(e.getValue()));
      }

   }

   private static void readOverridesBuf(FriendlyByteBuf buf, Map<UUID, Boolean> out) {
      int count = clampCount(buf.readVarInt());

      for(int i = 0; i < count; ++i) {
         UUID uuid = buf.readUUID();
         out.put(uuid, buf.readBoolean());
      }

   }

   private static void writeStringsBuf(FriendlyByteBuf buf, Set<String> set) {
      buf.writeVarInt(set.size());

      for(String s : set) {
         buf.writeUtf(s, 128);
      }

   }

   private static void readStringsBuf(FriendlyByteBuf buf, Set<String> out) {
      int count = clampCount(buf.readVarInt());
      List<String> tmp = new ArrayList(count);

      for(int i = 0; i < count; ++i) {
         tmp.add(buf.readUtf(128));
      }

      for(String s : tmp) {
         if (s != null && !s.isBlank()) {
            out.add(s);
         }
      }

   }
}
