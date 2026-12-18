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
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

public final class XiamenEsbState extends SavedData {
   public static final String ID = "mtrlte_esb";
   private static final String TAG_ENTRIES = "Engagements";
   private static final String TAG_DIMENSION = "Dimension";
   private static final String TAG_PLATFORM = "PlatformId";
   private static final String TAG_PLATFORM_NAME = "PlatformName";
   private static final String TAG_LEGACY_STATION = "StationId";
   private static final String TAG_STATION_NAME = "StationName";
   private static final String TAG_BUTTONS = "Buttons";
   private static final String TAG_TRAINS = "Trains";
   private static final String TAG_BY = "By";
   private static final String TAG_BY_NAME = "ByName";
   private static final String TAG_DISPATCH_UNSUPPORTED = "DispatchUnsupported";
   private final Map<XiamenEsbState.Key, XiamenEsbState.Engagement> entries = new LinkedHashMap();

   public XiamenEsbState() {
   }

   public XiamenEsbState(CompoundTag nbt) {
      this.read(nbt);
   }

   public static XiamenEsbState get(MinecraftServer server) {
      if (server == null) {
         return new XiamenEsbState();
      } else {
         ServerLevel overworld = server.overworld();
         return overworld == null ? new XiamenEsbState() : (XiamenEsbState)overworld.getDataStorage().computeIfAbsent(XiamenEsbState::new, XiamenEsbState::new, "mtrlte_esb");
      }
   }

   @Nullable
   public XiamenEsbState.Engagement find(ResourceKey<Level> dimension, long platformId) {
      return (XiamenEsbState.Engagement)this.entries.get(new XiamenEsbState.Key(dimension, platformId));
   }

   @Nullable
   public XiamenEsbState.Engagement findByButton(ResourceKey<Level> dimension, BlockPos pos) {
      for(XiamenEsbState.Engagement engagement : this.entries.values()) {
         if (engagement.dimension.equals(dimension) && engagement.buttons.contains(pos)) {
            return engagement;
         }
      }

      return null;
   }

   public Collection<XiamenEsbState.Engagement> all() {
      return new ArrayList(this.entries.values());
   }

   public boolean isEmpty() {
      return this.entries.isEmpty();
   }

   public XiamenEsbState.Engagement put(XiamenEsbState.Engagement engagement) {
      this.entries.put(engagement.key(), engagement);
      this.setDirty();
      return engagement;
   }

   public void remove(XiamenEsbState.Engagement engagement) {
      if (this.entries.remove(engagement.key()) != null) {
         this.setDirty();
      }

   }

   public void touch() {
      this.setDirty();
   }

   public CompoundTag save(CompoundTag nbt) {
      ListTag list = new ListTag();

      for(XiamenEsbState.Engagement engagement : this.entries.values()) {
         CompoundTag tag = new CompoundTag();
         tag.putString("Dimension", engagement.dimension.location().toString());
         tag.putLong("PlatformId", engagement.platformId);
         tag.putString("PlatformName", engagement.platformName == null ? "" : engagement.platformName);
         tag.putString("StationName", engagement.stationName == null ? "" : engagement.stationName);
         long[] buttons = new long[engagement.buttons.size()];
         int i = 0;

         for(BlockPos pos : engagement.buttons) {
            buttons[i++] = pos.asLong();
         }

         tag.putLongArray("Buttons", buttons);
         long[] trains = new long[engagement.trains.size()];
         i = 0;

         for(Long id : engagement.trains) {
            if (id != null) {
               trains[i++] = id;
            }
         }

         tag.putLongArray("Trains", trains);
         tag.putString("By", engagement.by == null ? "" : engagement.by.toString());
         tag.putString("ByName", engagement.byName == null ? "" : engagement.byName);
         tag.putBoolean("DispatchUnsupported", engagement.dispatchUnsupported);
         list.add(tag);
      }

      nbt.put("Engagements", list);
      return nbt;
   }

   private void read(CompoundTag nbt) {
      if (nbt.contains("Engagements", 9)) {
         ListTag list = nbt.getList("Engagements", 10);

         for(int i = 0; i < list.size(); ++i) {
            CompoundTag tag = list.getCompound(i);

            try {
               ResourceKey<Level> dimension = dimensionOf(tag.getString("Dimension"));
               if (dimension != null) {
                  long platformId = tag.getLong("PlatformId");
                  if (platformId <= 0L) {
                     if (tag.contains("StationId")) {
                        LteLog.LOGGER.info("[lte] esb: ignoring legacy station-based engagement (stationId={})", tag.getLong("StationId"));
                     }
                  } else {
                     XiamenEsbState.Engagement engagement = new XiamenEsbState.Engagement(dimension, platformId);
                     engagement.stationName = tag.getString("StationName");
                     engagement.platformName = tag.getString("PlatformName");

                     for(long packed : tag.getLongArray("Buttons")) {
                        engagement.buttons.add(BlockPos.of(packed));
                     }

                     for(long trainId : tag.getLongArray("Trains")) {
                        if (trainId != 0L) {
                           engagement.trains.add(trainId);
                        }
                     }

                     String by = tag.getString("By");
                     if (!by.isBlank()) {
                        try {
                           engagement.by = UUID.fromString(by);
                        } catch (IllegalArgumentException var14) {
                           engagement.by = null;
                        }
                     }

                     engagement.byName = tag.getString("ByName");
                     engagement.dispatchUnsupported = tag.getBoolean("DispatchUnsupported");
                     this.entries.put(engagement.key(), engagement);
                  }
               }
            } catch (Throwable var15) {
               LteLog.LOGGER.warn("[lte] esb: skipping unreadable engagement entry #{}", i, var15);
            }
         }

      }
   }

   @Nullable
   private static ResourceKey<Level> dimensionOf(String value) {
      if (value != null && !value.isBlank()) {
         ResourceLocation id = ResourceLocation.tryParse(value);
         return id == null ? null : ResourceKey.create(Registries.DIMENSION, id);
      } else {
         return null;
      }
   }

   public List<Long> platformIds() {
      List<Long> ids = new ArrayList();

      for(XiamenEsbState.Engagement engagement : this.entries.values()) {
         ids.add(engagement.platformId);
      }

      return ids;
   }

   public static final class Engagement {
      public final ResourceKey<Level> dimension;
      public final long platformId;
      public String stationName = "";
      public String platformName = "";
      public final Set<BlockPos> buttons = new LinkedHashSet();
      public final Set<Long> trains = new LinkedHashSet();
      public UUID by;
      public String byName = "";
      public boolean dispatchUnsupported;

      public Engagement(ResourceKey<Level> dimension, long platformId) {
         this.dimension = dimension;
         this.platformId = platformId;
      }

      public XiamenEsbState.Key key() {
         return new XiamenEsbState.Key(this.dimension, this.platformId);
      }
   }

   public static record Key(ResourceKey<Level> dimension, long platformId) {
   }
}
