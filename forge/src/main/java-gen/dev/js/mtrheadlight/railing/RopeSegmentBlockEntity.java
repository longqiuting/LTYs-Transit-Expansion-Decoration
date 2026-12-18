package dev.js.mtrheadlight.railing;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class RopeSegmentBlockEntity extends BlockEntity {
   private static final String TAG_ROPES = "Ropes";
   private static final String TAG_A = "A";
   private static final String TAG_B = "B";
   private static final String TAG_BOXES = "Boxes";
   private static final String TAG_CONFIG = "Config";
   private final Map<RopeSegmentBlockEntity.PairKey, RopeSegmentBlockEntity.Piece> pieces = new LinkedHashMap();
   private VoxelShape shape = Shapes.empty();
   private VoxelShape collisionShape = Shapes.empty();
   private boolean shapeDirty = true;

   public RopeSegmentBlockEntity(BlockPos pos, BlockState state) {
      super(RopeFenceBlocks.segmentEntityType(), pos, state == null ? Blocks.AIR.defaultBlockState() : state);
   }

   public synchronized VoxelShape shape() {
      if (this.shapeDirty) {
         VoxelShape out = Shapes.empty();
         VoxelShape col = Shapes.empty();

         for(RopeSegmentBlockEntity.Piece piece : this.pieces.values()) {
            out = Shapes.or(out, RopeCollision.fromBoxes(piece.boxes));

            for(int i = 0; i + 5 < piece.boxes.length; i += 6) {
               float y0 = piece.boxes[i + 1];
               float y1 = Math.max(piece.boxes[i + 4], 0.5F);
               col = Shapes.or(col, Shapes.box((double)piece.boxes[i], (double)y0, (double)piece.boxes[i + 2], (double)piece.boxes[i + 3], (double)y1, (double)piece.boxes[i + 5]));
            }
         }

         this.shape = out;
         this.collisionShape = col;
         this.shapeDirty = false;
      }

      return this.shape;
   }

   public synchronized VoxelShape collisionShape() {
      this.shape();
      return this.collisionShape;
   }

   public synchronized boolean putPiece(RopeSegmentBlockEntity.PairKey key, float[] boxes, RopeConfig config) {
      float[] nextBoxes = boxes == null ? new float[0] : boxes;
      RopeConfig nextConfig = config == null ? new RopeConfig() : config.copy();
      RopeSegmentBlockEntity.Piece old = (RopeSegmentBlockEntity.Piece)this.pieces.get(key);
      if (old != null && Arrays.equals(old.boxes, nextBoxes) && sameConfig(old.config, nextConfig)) {
         return false;
      } else {
         this.pieces.put(key, new RopeSegmentBlockEntity.Piece(nextBoxes, nextConfig));
         this.shapeDirty = true;
         return true;
      }
   }

   public synchronized boolean removePiece(RopeSegmentBlockEntity.PairKey key) {
      if (this.pieces.remove(key) != null) {
         this.shapeDirty = true;
         return true;
      } else {
         return false;
      }
   }

   public synchronized boolean isEmpty() {
      return this.pieces.isEmpty();
   }

   public synchronized List<RopeSegmentBlockEntity.PairKey> keys() {
      return new ArrayList(this.pieces.keySet());
   }

   public synchronized RopeConfig configOf(RopeSegmentBlockEntity.PairKey key) {
      RopeSegmentBlockEntity.Piece piece = (RopeSegmentBlockEntity.Piece)this.pieces.get(key);
      return piece == null ? new RopeConfig() : piece.config.copy();
   }

   public void syncToClient() {
      this.setChanged();
      Level world = this.level;
      if (world != null && !world.isClientSide) {
         if (world instanceof ServerLevel) {
            ServerLevel serverWorld = (ServerLevel)world;
            serverWorld.getChunkSource().blockChanged(this.worldPosition);
         } else {
            BlockState state = world.getBlockState(this.worldPosition);
            world.sendBlockUpdated(this.worldPosition, state, state, 2);
         }

      }
   }

   private static boolean sameConfig(RopeConfig x, RopeConfig y) {
      return x != null && y != null && x.color == y.color && Double.compare(x.iconWidth, y.iconWidth) == 0 && Double.compare(x.iconHeight, y.iconHeight) == 0 && Double.compare(x.spacing, y.spacing) == 0 && Double.compare(x.sag, y.sag) == 0 && x.lockAspect == y.lockAspect && (x.icon == null ? "" : x.icon).equals(y.icon == null ? "" : y.icon) && (x.iconUrl == null ? "" : x.iconUrl).equals(y.iconUrl == null ? "" : y.iconUrl);
   }

   public void setLevel(Level world) {
      super.setLevel(world);
      if (world != null && !world.isClientSide) {
         RopeSegmentManager.onSegmentLoaded(world, this.worldPosition, this);
      }

   }

   public void setRemoved() {
      super.setRemoved();
      Level world = this.level;
      if (world != null && !world.isClientSide) {
         RopeSegmentManager.onSegmentRemoved(world, this.worldPosition);
      }

   }

   private static ListTag floatsToList(float[] values) {
      ListTag list = new ListTag();
      if (values != null) {
         for(float value : values) {
            list.add(FloatTag.valueOf(value));
         }
      }

      return list;
   }

   private static float[] listToFloats(ListTag list) {
      if (list != null && !list.isEmpty()) {
         float[] out = new float[list.size()];

         for(int i = 0; i < out.length; ++i) {
            out[i] = list.getFloat(i);
         }

         return out;
      } else {
         return new float[0];
      }
   }

   public void saveAdditional(CompoundTag nbt) {
      super.saveAdditional(nbt);
      ListTag list = new ListTag();
      synchronized(this) {
         for(Entry<RopeSegmentBlockEntity.PairKey, RopeSegmentBlockEntity.Piece> entry : this.pieces.entrySet()) {
            CompoundTag child = new CompoundTag();
            child.putLong("A", ((RopeSegmentBlockEntity.PairKey)entry.getKey()).a());
            child.putLong("B", ((RopeSegmentBlockEntity.PairKey)entry.getKey()).b());
            child.put("Boxes", floatsToList(((RopeSegmentBlockEntity.Piece)entry.getValue()).boxes));
            CompoundTag cfg = new CompoundTag();
            ((RopeSegmentBlockEntity.Piece)entry.getValue()).config.writeNbt(cfg);
            child.put("Config", cfg);
            list.add(child);
         }
      }

      nbt.put("Ropes", list);
   }

   public void load(CompoundTag nbt) {
      super.load(nbt);
      synchronized(this) {
         this.pieces.clear();
         ListTag list = nbt.getList("Ropes", 10);

         for(int i = 0; i < list.size(); ++i) {
            CompoundTag child = list.getCompound(i);
            RopeSegmentBlockEntity.PairKey key = new RopeSegmentBlockEntity.PairKey(child.getLong("A"), child.getLong("B"));
            float[] boxes = listToFloats(child.getList("Boxes", 5));
            RopeConfig cfg = child.contains("Config", 10) ? RopeConfig.readNbt(child.getCompound("Config")) : new RopeConfig();
            this.pieces.put(key, new RopeSegmentBlockEntity.Piece(boxes, cfg));
         }

         this.shapeDirty = true;
      }

      if (this.level != null && !this.level.isClientSide) {
         RopeSegmentManager.onSegmentLoaded(this.level, this.worldPosition, this);
      }

   }

   public CompoundTag getUpdateTag() {
      return this.saveWithoutMetadata();
   }

   public Packet<ClientGamePacketListener> getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }

   public static record PairKey(long a, long b) {
      public static RopeSegmentBlockEntity.PairKey of(BlockPos x, BlockPos y) {
         long lx = x.asLong();
         long ly = y.asLong();
         return lx <= ly ? new RopeSegmentBlockEntity.PairKey(lx, ly) : new RopeSegmentBlockEntity.PairKey(ly, lx);
      }

      public boolean contains(BlockPos pos) {
         long l = pos.asLong();
         return this.a == l || this.b == l;
      }

      public BlockPos first() {
         return BlockPos.of(this.a);
      }

      public BlockPos second() {
         return BlockPos.of(this.b);
      }
   }

   public static final class Piece {
      final float[] boxes;
      final RopeConfig config;

      Piece(float[] boxes, RopeConfig config) {
         this.boxes = boxes == null ? new float[0] : boxes;
         this.config = config == null ? new RopeConfig() : config.copy();
      }
   }
}
