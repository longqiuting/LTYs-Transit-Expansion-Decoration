package dev.js.mtrheadlight.railing;

import dev.js.mtrheadlight.LteLog;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class RopeSegmentManager {
   private static final Map<Level, RopeSegmentManager.WorldState> WORLDS = new WeakHashMap();
   private static final int ORPHAN_CHECKS_PER_TICK = 16;
   private static boolean loggedError;

   private RopeSegmentManager() {
   }

   public static void onLinksChanged(Level world, BlockPos pos) {
      if (world != null && !world.isClientSide && pos != null) {
         RopeSegmentManager.WorldState st = state(world);
         BlockPos immutable = pos.immutable();
         st.nodes.add(immutable);
         st.pendingNodes.add(immutable);
      }
   }

   public static void onNodeRemoved(Level world, BlockPos pos) {
      if (world != null && !world.isClientSide && pos != null) {
         RopeSegmentManager.WorldState st = state(world);
         st.pendingNodes.add(pos.immutable());
      }
   }

   public static void onSegmentLoaded(Level world, BlockPos pos, RopeSegmentBlockEntity be) {
      if (world != null && !world.isClientSide && pos != null && be != null) {
         RopeSegmentManager.WorldState st = state(world);
         BlockPos immutable = pos.immutable();

         for(RopeSegmentBlockEntity.PairKey key : be.keys()) {
            ((Set)st.pairCells.computeIfAbsent(key, (k) -> ConcurrentHashMap.newKeySet())).add(immutable);
         }

         queueOrphan(st, immutable);
      }
   }

   public static void onSegmentRemoved(Level world, BlockPos pos) {
      if (world != null && !world.isClientSide && pos != null) {
         RopeSegmentManager.WorldState st = stateIfPresent(world);
         if (st != null) {
            synchronized(st) {
               st.orphanQueued.remove(pos);
               st.orphanQueue.remove(pos);
            }
         }
      }
   }

   public static void onChunkLoad(Level world, LevelChunk chunk) {
      if (world != null && !world.isClientSide && chunk != null) {
         RopeSegmentManager.WorldState st = stateIfPresent(world);
         if (st != null && !st.nodes.isEmpty()) {
            ChunkPos cp = chunk.getPos();

            for(BlockPos node : new ArrayList<BlockPos>(st.nodes)) {
               if (node != null) {
                  int nx = node.getX();
                  int nz = node.getZ();
                  if (nx >> 4 == cp.x && nz >> 4 == cp.z) {
                     st.pendingNodes.add(node.immutable());
                  } else if (chunkReady(world, node)) {
                     BlockEntity var9 = world.getBlockEntity(node);
                     if (var9 instanceof RopeFenceBlockEntity) {
                        RopeFenceBlockEntity be = (RopeFenceBlockEntity)var9;

                        for(BlockPos peer : be.links()) {
                           if (peer != null) {
                              int minX = (Math.min(nx, peer.getX()) >> 4) - 1;
                              int maxX = (Math.max(nx, peer.getX()) >> 4) + 1;
                              int minZ = (Math.min(nz, peer.getZ()) >> 4) - 1;
                              int maxZ = (Math.max(nz, peer.getZ()) >> 4) + 1;
                              if (cp.x >= minX && cp.x <= maxX && cp.z >= minZ && cp.z <= maxZ) {
                                 st.pendingNodes.add(node.immutable());
                                 break;
                              }
                           }
                        }
                     }
                  }
               }
            }

         }
      }
   }

   public static void tick() {
      List<Entry<Level, RopeSegmentManager.WorldState>> snapshot;
      synchronized(WORLDS) {
         if (WORLDS.isEmpty()) {
            return;
         }

         snapshot = new ArrayList(WORLDS.entrySet());
      }

      Iterator var13 = snapshot.iterator();

      while(true) {
         Level world;
         RopeSegmentManager.WorldState st;
         while(true) {
            if (!var13.hasNext()) {
               return;
            }

            Entry<Level, RopeSegmentManager.WorldState> entry = (Entry)var13.next();
            world = (Level)entry.getKey();
            st = (RopeSegmentManager.WorldState)entry.getValue();
            if (world != null && !world.isClientSide) {
               if (!(world instanceof ServerLevel)) {
                  break;
               }

               ServerLevel serverWorld = (ServerLevel)world;
               MinecraftServer srv = serverWorld.getServer();
               if (srv != null && !srv.isRunning()) {
                  break;
               }
            }
         }

         if (!st.pendingNodes.isEmpty()) {
            for(BlockPos node : new ArrayList<BlockPos>(st.pendingNodes)) {
               if (st.pendingNodes.remove(node)) {
                  if (!chunkReady(world, node)) {
                     st.pendingNodes.add(node);
                  } else {
                     try {
                        processNode(world, st, node);
                     } catch (Throwable var10) {
                        logError("node recompute", var10);
                     }
                  }
               }
            }
         }

         int checks = 0;

         while(checks++ < 16) {
            BlockPos pos;
            synchronized(st) {
               pos = (BlockPos)st.orphanQueue.poll();
               if (pos != null) {
                  st.orphanQueued.remove(pos);
               }
            }

            if (pos == null) {
               break;
            }

            if (chunkReady(world, pos)) {
               try {
                  checkOrphan(world, st, pos);
               } catch (Throwable var9) {
                  logError("orphan check", var9);
               }
            }
         }
      }
   }

   private static void processNode(Level world, RopeSegmentManager.WorldState st, BlockPos node) {
      BlockState state = world.getBlockState(node);
      if (state.getBlock() instanceof RopeFenceBlock) {
         BlockEntity rotationABe = world.getBlockEntity(node);
         if (rotationABe instanceof RopeFenceBlockEntity) {
            RopeFenceBlockEntity be = (RopeFenceBlockEntity)rotationABe;
            st.nodes.add(node.immutable());

            for(RopeSegmentBlockEntity.PairKey key : new ArrayList<RopeSegmentBlockEntity.PairKey>(st.pairCells.keySet())) {
               if (key.contains(node)) {
                  BlockPos a = key.first();
                  BlockPos b = key.second();
                  if (chunkReady(world, a) && chunkReady(world, b) && !pairAlive(world, a, b)) {
                     removePair(world, st, key);
                  }
               }
            }

            int rotationA = RopeFenceBlock.rotationOf(state);

            for(RopeFenceBlockEntity.Link link : be.linkEntries()) {
               BlockPos peer = link.pos();
               if (peer != null && !peer.equals(node) && be.hasLink(peer) && chunkReady(world, peer)) {
                  BlockState peerState = world.getBlockState(peer);
                  if (peerState.getBlock() instanceof RopeFenceBlock) {
                     BlockEntity rotationB = world.getBlockEntity(peer);
                     if (rotationB instanceof RopeFenceBlockEntity) {
                        RopeFenceBlockEntity back = (RopeFenceBlockEntity)rotationB;
                        if (back.hasLink(node)) {
                           if (node.asLong() > peer.asLong()) {
                              st.pendingNodes.add(peer.immutable());
                           } else {
                              int rotationBLted = RopeFenceBlock.rotationOf(peerState);
                              int[] pair = RopeFenceBlock.shortestPair(node, rotationA, peer, rotationBLted);
                              Vec3 from = RopeFenceBlock.connectorPoint(node, rotationA, pair[0]);
                              Vec3 to = RopeFenceBlock.connectorPoint(peer, rotationBLted, pair[1]);
                              double straight = from.distanceTo(to);
                              if (!(straight < 1.0E-4D)) {
                                 RopeConfig cfg = link.config();
                                 double sagParam = Double.isFinite(cfg.sag) && cfg.sag > 0.0D ? cfg.sag : 0.0D;
                                 double sag = sagParam <= 0.0D ? 0.0D : sagParam * Math.min(1.0D, straight / 4.0D);
                                 Map<BlockPos, VoxelShape> cells = RopeCollision.cellsAlong(from, to, sag);
                                 rebuildPair(world, st, RopeSegmentBlockEntity.PairKey.of(node, peer), node, peer, cells, cfg);
                              }
                           }
                        }
                     }
                  }
               }
            }

            return;
         }
      }

      st.nodes.remove(node);

      for(RopeSegmentBlockEntity.PairKey key : new ArrayList<RopeSegmentBlockEntity.PairKey>(st.pairCells.keySet())) {
         if (key.contains(node)) {
            removePair(world, st, key);
         }
      }

   }

   private static void rebuildPair(Level world, RopeSegmentManager.WorldState st, RopeSegmentBlockEntity.PairKey key, BlockPos a, BlockPos b, Map<BlockPos, VoxelShape> cells, RopeConfig config) {
      Set<BlockPos> target = new HashSet();

      for(BlockPos cell : cells.keySet()) {
         if (!cell.equals(a) && !cell.equals(b)) {
            target.add(cell.immutable());
         }
      }

      Set<BlockPos> old = (Set)st.pairCells.get(key);
      if (old != null) {
         for(BlockPos cell : new ArrayList<BlockPos>(old)) {
            if (!target.contains(cell)) {
               removePieceAt(world, st, key, cell);
            }
         }
      }

      Set<BlockPos> placed = ConcurrentHashMap.newKeySet();

      for(Entry<BlockPos, VoxelShape> entry : cells.entrySet()) {
         BlockPos cell = (BlockPos)entry.getKey();
         if (!cell.equals(a) && !cell.equals(b)) {
            if (upsertCell(world, st, key, cell, (VoxelShape)entry.getValue(), config)) {
               placed.add(cell.immutable());
            } else {
               removePieceAt(world, st, key, cell);
            }
         }
      }

      if (placed.isEmpty()) {
         st.pairCells.remove(key);
      } else {
         st.pairCells.put(key, placed);
      }

   }

   private static boolean upsertCell(Level world, RopeSegmentManager.WorldState st, RopeSegmentBlockEntity.PairKey key, BlockPos cell, VoxelShape shape, RopeConfig config) {
      if (!chunkReady(world, cell)) {
         return false;
      } else {
         float[] boxes = RopeCollision.toBoxes(shape);
         BlockState cur = world.getBlockState(cell);
         if (cur.getBlock() instanceof RopeSegmentBlock) {
            BlockEntity var11 = world.getBlockEntity(cell);
            if (var11 instanceof RopeSegmentBlockEntity) {
               RopeSegmentBlockEntity be = (RopeSegmentBlockEntity)var11;
               if (be.putPiece(key, boxes, config)) {
                  be.syncToClient();
               }

               return true;
            } else {
               return false;
            }
         } else if (!cur.isAir()) {
            return false;
         } else if (!world.setBlock(cell, RopeFenceBlocks.segmentBlock().defaultBlockState(), 3)) {
            return false;
         } else {
            BlockEntity var9 = world.getBlockEntity(cell);
            if (var9 instanceof RopeSegmentBlockEntity) {
               RopeSegmentBlockEntity be = (RopeSegmentBlockEntity)var9;
               be.putPiece(key, boxes, config);
               be.syncToClient();
               return true;
            } else {
               return false;
            }
         }
      }
   }

   private static void removePair(Level world, RopeSegmentManager.WorldState st, RopeSegmentBlockEntity.PairKey key) {
      Set<BlockPos> cells = (Set)st.pairCells.remove(key);
      if (cells != null) {
         for(BlockPos cell : cells) {
            removeBlockPiece(world, key, cell);
         }

      }
   }

   private static void removePieceAt(Level world, RopeSegmentManager.WorldState st, RopeSegmentBlockEntity.PairKey key, BlockPos cell) {
      Set<BlockPos> cells = (Set)st.pairCells.get(key);
      if (cells != null) {
         cells.remove(cell);
      }

      removeBlockPiece(world, key, cell);
   }

   private static void removeBlockPiece(Level world, RopeSegmentBlockEntity.PairKey key, BlockPos cell) {
      if (cell != null && chunkReady(world, cell)) {
         if (world.getBlockState(cell).getBlock() instanceof RopeSegmentBlock) {
            BlockEntity var4 = world.getBlockEntity(cell);
            if (var4 instanceof RopeSegmentBlockEntity) {
               RopeSegmentBlockEntity be = (RopeSegmentBlockEntity)var4;
               if (be.removePiece(key)) {
                  if (be.isEmpty()) {
                     world.removeBlock(cell, false);
                  } else {
                     be.syncToClient();
                  }
               }

            }
         }
      }
   }

   private static void checkOrphan(Level world, RopeSegmentManager.WorldState st, BlockPos pos) {
      BlockState state = world.getBlockState(pos);
      if (state.getBlock() instanceof RopeSegmentBlock) {
         BlockEntity requeue = world.getBlockEntity(pos);
         if (requeue instanceof RopeSegmentBlockEntity) {
            RopeSegmentBlockEntity be = (RopeSegmentBlockEntity)requeue;
            boolean var12 = false;
            boolean changed = false;

            for(RopeSegmentBlockEntity.PairKey key : be.keys()) {
               BlockPos a = key.first();
               BlockPos b = key.second();
               if (chunkReady(world, a) && chunkReady(world, b)) {
                  if (!pairAlive(world, a, b) && be.removePiece(key)) {
                     changed = true;
                     Set<BlockPos> cells = (Set)st.pairCells.get(key);
                     if (cells != null) {
                        cells.remove(pos);
                        if (cells.isEmpty()) {
                           st.pairCells.remove(key, cells);
                        }
                     }
                  }
               } else {
                  var12 = true;
               }
            }

            if (be.isEmpty()) {
               world.removeBlock(pos, false);
            } else if (changed) {
               be.syncToClient();
            }

            if (var12) {
               queueOrphan(st, pos);
            }

         }
      }
   }

   private static boolean pairAlive(Level world, BlockPos a, BlockPos b) {
      BlockState sa = world.getBlockState(a);
      BlockState sb = world.getBlockState(b);
      if (sa.getBlock() instanceof RopeFenceBlock && sb.getBlock() instanceof RopeFenceBlock) {
         BlockEntity var7 = world.getBlockEntity(a);
         if (var7 instanceof RopeFenceBlockEntity) {
            RopeFenceBlockEntity ba = (RopeFenceBlockEntity)var7;
            if (ba.hasLink(b)) {
               var7 = world.getBlockEntity(b);
               if (var7 instanceof RopeFenceBlockEntity) {
                  RopeFenceBlockEntity bb = (RopeFenceBlockEntity)var7;
                  if (bb.hasLink(a)) {
                     return true;
                  }
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static void queueOrphan(RopeSegmentManager.WorldState st, BlockPos pos) {
      synchronized(st) {
         if (st.orphanQueued.add(pos)) {
            st.orphanQueue.add(pos);
         }

      }
   }

   private static RopeSegmentManager.WorldState state(Level world) {
      synchronized(WORLDS) {
         RopeSegmentManager.WorldState st = (RopeSegmentManager.WorldState)WORLDS.get(world);
         if (st == null) {
            st = new RopeSegmentManager.WorldState(world);
            WORLDS.put(world, st);
         }

         return st;
      }
   }

   private static RopeSegmentManager.WorldState stateIfPresent(Level world) {
      synchronized(WORLDS) {
         return (RopeSegmentManager.WorldState)WORLDS.get(world);
      }
   }

   public static void clearAll() {
      synchronized(WORLDS) {
         WORLDS.clear();
      }
   }

   private static boolean chunkReady(Level world, BlockPos pos) {
      int cx = pos.getX() >> 4;
      int cz = pos.getZ() >> 4;
      if (world instanceof ServerLevel) {
         ServerLevel serverWorld = (ServerLevel)world;
         return serverWorld.getChunk(cx, cz, ChunkStatus.FULL, false) != null;
      } else {
         return world.getChunk(cx, cz) != null;
      }
   }

   private static void logError(String what, Throwable t) {
      if (!loggedError) {
         loggedError = true;
         LteLog.LOGGER.warn("[lte] rope segment manager: {} failed", what, t);
      }

   }

   private static final class WorldState {
      final WeakReference<Level> worldRef;
      final Set<BlockPos> nodes = ConcurrentHashMap.newKeySet();
      final Set<BlockPos> pendingNodes = ConcurrentHashMap.newKeySet();
      final Map<RopeSegmentBlockEntity.PairKey, Set<BlockPos>> pairCells = new ConcurrentHashMap();
      final Deque<BlockPos> orphanQueue = new ArrayDeque();
      final Set<BlockPos> orphanQueued = new HashSet();

      WorldState(Level world) {
         this.worldRef = new WeakReference(world);
      }
   }
}
