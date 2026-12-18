package dev.js.mtrheadlight.railing;

import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

public final class RopeConfigState extends SavedData {
   public static final String ID = "mtrlte_rope_fence_configs";
   private final Map<UUID, RopeConfig> perPlayer = new ConcurrentHashMap();

   public RopeConfigState() {
   }

   public RopeConfigState(CompoundTag nbt) {
      if (nbt != null) {
         for(String key : nbt.getAllKeys()) {
            try {
               UUID id = UUID.fromString(key);
               this.perPlayer.put(id, RopeConfig.readNbt(nbt.getCompound(key)));
            } catch (Throwable var5) {
            }
         }

      }
   }

   public static RopeConfigState get(MinecraftServer server) {
      if (server == null) {
         return new RopeConfigState();
      } else {
         ServerLevel overworld = server.overworld();
         return overworld == null ? new RopeConfigState() : (RopeConfigState)overworld.getDataStorage().computeIfAbsent(RopeConfigState::new, RopeConfigState::new, "mtrlte_rope_fence_configs");
      }
   }

   public RopeConfig get(UUID player) {
      if (player == null) {
         return new RopeConfig();
      } else {
         RopeConfig cfg = (RopeConfig)this.perPlayer.get(player);
         return cfg == null ? new RopeConfig() : cfg.copy();
      }
   }

   public void set(UUID player, RopeConfig cfg) {
      if (player != null && cfg != null) {
         RopeConfig copy = cfg.copy();
         copy.clamp();
         this.perPlayer.put(player, copy);
         this.setDirty();
      }
   }

   public double maxSag() {
      double best = 0.0D;

      for(RopeConfig cfg : this.perPlayer.values()) {
         if (cfg != null && Double.isFinite(cfg.sag) && cfg.sag > best) {
            best = cfg.sag;
         }
      }

      return best;
   }

   public CompoundTag save(CompoundTag nbt) {
      for(Entry<UUID, RopeConfig> entry : this.perPlayer.entrySet()) {
         CompoundTag child = new CompoundTag();
         ((RopeConfig)entry.getValue()).writeNbt(child);
         nbt.put(((UUID)entry.getKey()).toString(), child);
      }

      return nbt;
   }
}
