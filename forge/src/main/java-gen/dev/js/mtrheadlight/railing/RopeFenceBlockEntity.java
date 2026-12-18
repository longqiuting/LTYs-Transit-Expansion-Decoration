package dev.js.mtrheadlight.railing;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class RopeFenceBlockEntity extends BlockEntity {
   private static final String TAG_LINKS = "Links";
   private static final String TAG_POS = "Pos";
   private static final String TAG_CONFIG = "Config";
   private final List<RopeFenceBlockEntity.Link> links = new ArrayList();

   public RopeFenceBlockEntity(BlockPos pos, BlockState state) {
      super(RopeFenceBlocks.entityType(), pos, state == null ? Blocks.AIR.defaultBlockState() : state);
   }

   public List<BlockPos> links() {
      List<BlockPos> out = new ArrayList(this.links.size());

      for(RopeFenceBlockEntity.Link link : this.links) {
         out.add(link.pos());
      }

      return out;
   }

   public List<RopeFenceBlockEntity.Link> linkEntries() {
      List<RopeFenceBlockEntity.Link> out = new ArrayList(this.links.size());

      for(RopeFenceBlockEntity.Link link : this.links) {
         out.add(new RopeFenceBlockEntity.Link(link.pos(), link.config));
      }

      return out;
   }

   public boolean hasLink(BlockPos peer) {
      if (peer == null) {
         return false;
      } else {
         for(RopeFenceBlockEntity.Link link : this.links) {
            if (link.pos().equals(peer)) {
               return true;
            }
         }

         return false;
      }
   }

   public RopeConfig configFor(BlockPos peer) {
      if (peer != null) {
         for(RopeFenceBlockEntity.Link link : this.links) {
            if (link.pos().equals(peer)) {
               return link.config();
            }
         }
      }

      return new RopeConfig();
   }

   public boolean addLink(BlockPos peer) {
      return this.addLink(peer, new RopeConfig());
   }

   public boolean addLink(BlockPos peer, RopeConfig config) {
      if (peer != null && !peer.equals(this.worldPosition) && !this.hasLink(peer)) {
         this.links.add(new RopeFenceBlockEntity.Link(peer, config));
         return true;
      } else {
         return false;
      }
   }

   public boolean removeLink(BlockPos peer) {
      if (peer == null) {
         return false;
      } else {
         for(int i = 0; i < this.links.size(); ++i) {
            if (((RopeFenceBlockEntity.Link)this.links.get(i)).pos().equals(peer)) {
               this.links.remove(i);
               return true;
            }
         }

         return false;
      }
   }

   public void unlinkAll(Level world) {
      if (world != null && !world.isClientSide && !this.links.isEmpty()) {
         for(BlockPos peer : this.links()) {
            if (world.hasChunk(peer.getX() >> 4, peer.getZ() >> 4)) {
               BlockEntity var5 = world.getBlockEntity(peer);
               if (var5 instanceof RopeFenceBlockEntity) {
                  RopeFenceBlockEntity other = (RopeFenceBlockEntity)var5;
                  if (other.removeLink(this.worldPosition)) {
                     other.markLinksChanged();
                  }
               }
            }
         }

         this.links.clear();
      } else {
         this.links.clear();
      }
   }

   public void markLinksChanged() {
      this.setChanged();
      Level world = this.level;
      if (world != null) {
         RopeSegmentManager.onLinksChanged(world, this.worldPosition);
         if (!world.isClientSide) {
            BlockState state = world.getBlockState(this.worldPosition);
            world.sendBlockUpdated(this.worldPosition, state, state, 2);
         }
      }
   }

   public void setLevel(Level world) {
      super.setLevel(world);
      if (world != null) {
         RopeSegmentManager.onLinksChanged(world, this.worldPosition);
      }

   }

   public void setRemoved() {
      super.setRemoved();
      Level world = this.level;
      if (world != null) {
         RopeSegmentManager.onNodeRemoved(world, this.worldPosition);
      }

   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      ListTag list = new ListTag();

      for(RopeFenceBlockEntity.Link link : this.links) {
         CompoundTag child = new CompoundTag();
         child.putLong("Pos", link.pos().asLong());
         CompoundTag cfg = new CompoundTag();
         link.config.writeNbt(cfg);
         child.put("Config", cfg);
         list.add(child);
      }

      nbt.put("Links", list);
   }

   public void load(CompoundTag nbt) {
      super.load(nbt);
      this.links.clear();
      if (nbt.contains("Links", 12)) {
         for(long packed : nbt.getLongArray("Links")) {
            this.links.add(new RopeFenceBlockEntity.Link(BlockPos.of(packed), new RopeConfig()));
         }
      } else {
         ListTag list = nbt.getList("Links", 10);

         for(int i = 0; i < list.size(); ++i) {
            CompoundTag child = list.getCompound(i);
            BlockPos peer = BlockPos.of(child.getLong("Pos"));
            RopeConfig cfg = child.contains("Config", 10) ? RopeConfig.readNbt(child.getCompound("Config")) : new RopeConfig();
            this.links.add(new RopeFenceBlockEntity.Link(peer, cfg));
         }
      }

      if (this.level != null) {
         RopeSegmentManager.onLinksChanged(this.level, this.worldPosition);
      }

   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }

   public Packet<ClientGamePacketListener> getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public static final class Link {
      private final BlockPos pos;
      private final RopeConfig config;

      public Link(BlockPos pos, RopeConfig config) {
         this.pos = pos.immutable();
         this.config = config == null ? new RopeConfig() : config.copy();
      }

      public BlockPos pos() {
         return this.pos;
      }

      public RopeConfig config() {
         return this.config.copy();
      }
   }
}
