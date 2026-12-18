package dev.js.mtrheadlight.dashboard;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

public final class DashboardState extends SavedData {
   public static final String ID = "mtrlte_dashboard";
   private final DashboardSettings data = new DashboardSettings();

   public DashboardState() {
      DashboardCache.setServerMirror(this.data);
   }

   public DashboardState(CompoundTag nbt) {
      this.data.readNbt(nbt);
      DashboardCache.setServerMirror(this.data);
   }

   public static DashboardState get(MinecraftServer server) {
      if (server == null) {
         return new DashboardState();
      } else {
         ServerLevel overworld = server.overworld();
         return overworld == null ? new DashboardState() : (DashboardState)overworld.getDataStorage().computeIfAbsent(DashboardState::new, DashboardState::new, "mtrlte_dashboard");
      }
   }

   public DashboardSettings get() {
      return this.data.copy();
   }

   public void set(DashboardSettings incoming) {
      this.data.copyEditableFrom(incoming);
      this.setDirty();
      DashboardCache.setServerMirror(this.data);
   }

   public boolean registerKnown(UUID uuid, String name) {
      boolean changed = this.data.registerKnown(uuid, name);
      if (changed) {
         this.setDirty();
         DashboardCache.setServerMirror(this.data);
      }

      return changed;
   }

   public boolean ensureOwner(MinecraftServer server, ServerPlayer player) {
      if (this.data.owner() == null && player != null) {
         return !DashboardRules.isOwnerCandidate(server, player) && !Boolean.TRUE.equals(this.data.override(DashboardScope.EDIT, player.getUUID())) ? false : this.claimOwner(player.getUUID());
      } else {
         return false;
      }
   }

   public boolean claimOwner(UUID uuid) {
      if (uuid != null && !uuid.equals(this.data.owner())) {
         this.data.setOwner(uuid);
         this.setDirty();
         DashboardCache.setServerMirror(this.data);
         return true;
      } else {
         return false;
      }
   }

   public CompoundTag save(CompoundTag nbt) {
      this.data.writeNbt(nbt);
      return nbt;
   }
}
