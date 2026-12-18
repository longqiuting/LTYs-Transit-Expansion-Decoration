package dev.js.mtrheadlight.xiamen.esb;

import dev.js.mtrheadlight.LteLog;
import dev.js.mtrheadlight.dashboard.DashboardRules;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import mtr.data.AreaBase;
import mtr.data.RailwayData;
import mtr.data.Route;
import mtr.data.Siding;
import mtr.data.Station;
import mtr.data.TrainServer;
import mtr.path.PathData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import dev.js.mtrheadlight.forge.platform.EsbCompat;

public final class XiamenEsbDispatch {
   public static final int ALARM_PERIOD_TICKS = 60;
   private static final String DISPATCH_MISSING_TEXT = "\u7d27\u6025\u505c\u8f66\u9700\u8981 MTR 3.6.7 \u53ca\u4ee5\u4e0a\u7684\u8c03\u5ea6\u63a5\u53e3\uff0c\u5f53\u524d MTR \u7248\u672c\u4e0d\u652f\u6301";
   private static Boolean dispatchClassPresent;
   private static final int MAX_DISPATCH_PER_PRESS = 2;
   private static final int BUTTON_SCAN_MARGIN = 8;
   private static final int BUTTON_SCAN_LIMIT = 48;
   private static final int BUTTON_SCAN_BUDGET = 400000;
   private static final Map<XiamenEsbState.Key, Deque<XiamenEsbDispatch.Pending>> PENDING = new HashMap();
   private static int tickCounter;
   private static volatile boolean dispatchMissing;

   private static boolean dispatchClassPresent() {
      if (dispatchClassPresent != null) {
         return dispatchClassPresent;
      } else {
         try {
            Class.forName("mtr.dispatch.TrainDispatchService");
            dispatchClassPresent = Boolean.TRUE;
            return true;
         } catch (Throwable var1) {
            dispatchClassPresent = Boolean.FALSE;
            if (!dispatchMissing) {
               dispatchMissing = true;
               LteLog.LOGGER.warn("[lte] esb: MTR without mtr.dispatch (need 3.6.7+); emergency stop runs in prompt/alarm-only mode", var1);
            }

            return false;
         }
      }
   }

   private XiamenEsbDispatch() {
   }

   public static boolean isEngaged(ServerLevel world, BlockPos pos) {
      MinecraftServer server = world.getServer();
      if (server == null) {
         return false;
      } else {
         XiamenEsbState state = XiamenEsbState.get(server);
         if (state.findByButton(world.dimension(), pos) != null) {
            return true;
         } else {
            XiamenEsbStations.Resolved resolved = XiamenEsbStations.resolve(world, pos);
            return resolved != null && state.find(world.dimension(), resolved.platformId()) != null;
         }
      }
   }

   public static void toggle(ServerPlayer player, ServerLevel world, BlockPos pos) {
      MinecraftServer server = world.getServer();
      if (server != null) {
         if (!DashboardRules.canEsb(server, player)) {
            player.displayClientMessage(Component.literal("\u00a7c\u60a8\u6ca1\u6709\u6743\u9650\u64cd\u4f5c\u7d27\u6025\u505c\u8f66\u6309\u94ae"), false);
         } else {
            XiamenEsbState state = XiamenEsbState.get(server);
            ResourceKey<Level> dimension = world.dimension();
            XiamenEsbState.Engagement engaged = state.findByButton(dimension, pos);
            if (engaged == null) {
               XiamenEsbStations.Resolved resolved = XiamenEsbStations.resolve(world, pos);
               if (resolved != null) {
                  engaged = state.find(dimension, resolved.platformId());
               }
            }

            if (engaged != null) {
               release(player, world, engaged);
            } else {
               XiamenEsbStations.Resolved resolved = XiamenEsbStations.resolve(world, pos);
               if (resolved == null) {
                  player.displayClientMessage(Component.literal("\u00a7c\u672a\u7ed1\u5b9aMTR\u7ad9\u53f0"), false);
               } else {
                  boolean noDispatch = dispatchMissing || !dispatchClassPresent();
                  List<XiamenEsbDispatch.Hit> hits = noDispatch ? List.of() : findTrainsOnPlatforms(world, resolved);
                  String by = player.getName().getString();
                  UUID uuid = player.getUUID();
                  XiamenEsbState.Engagement engagement = new XiamenEsbState.Engagement(dimension, resolved.platformId());
                  engagement.stationName = resolved.name();
                  engagement.platformName = resolved.platformName();
                  engagement.by = uuid;
                  engagement.byName = by;
                  engagement.dispatchUnsupported = noDispatch;
                  engagement.buttons.addAll(discoverButtons(world, resolved, pos));
                  engagement.buttons.add(pos);
                  XiamenEsbState.Key key = engagement.key();
                  int immediate = 0;

                  for(XiamenEsbDispatch.Hit hit : hits) {
                     long trainId = hit.trainId();
                     if (immediate >= 2) {
                        enqueue(key, new XiamenEsbDispatch.Pending(trainId, EsbCompat.Action.EMERGENCY_STOP, uuid, by));
                     } else {
                        EsbCompat.Result result = execute(player, world, trainId, EsbCompat.Action.EMERGENCY_STOP, by);
                        if (result != null && result.ok()) {
                           ++immediate;
                           engagement.trains.add(trainId);
                        } else if (needsRetry(result)) {
                           enqueue(key, new XiamenEsbDispatch.Pending(trainId, EsbCompat.Action.EMERGENCY_STOP, uuid, by));
                        } else {
                           logRejected(trainId, EsbCompat.Action.EMERGENCY_STOP, result);
                        }
                     }
                  }

                  state.put(engagement);
                  XiamenEsbNet.engaged(server, engagement.dimension, engagement.platformId, noDispatch ? "\u7d27\u6025\u505c\u8f66\u9700\u8981 MTR 3.6.7 \u53ca\u4ee5\u4e0a\u7684\u8c03\u5ea6\u63a5\u53e3\uff0c\u5f53\u524d MTR \u7248\u672c\u4e0d\u652f\u6301" : alertText(resolved.name(), resolved.platformName(), routeNames(hits)));
                  int queued = pendingCount(key);
                  int buttons = engagement.buttons.size();
                  LteLog.LOGGER.info("[lte] esb engaged at {} {} platform={} ({} train(s) stopped, {} queued, {} button(s))", new Object[]{dimension.location(), pos, engagement.platformId, engagement.trains.size(), queued, buttons});
               }
            }
         }
      }
   }

   public static void onBlockRemoved(ServerLevel world, BlockPos pos, ServerPlayer player) {
      MinecraftServer server = world.getServer();
      if (server != null) {
         XiamenEsbState state = XiamenEsbState.get(server);
         ResourceKey<Level> dimension = world.dimension();
         XiamenEsbState.Engagement engaged = state.findByButton(dimension, pos);
         if (engaged != null) {
            engaged.buttons.remove(pos);
            state.touch();
            if (!engaged.buttons.isEmpty()) {
               LteLog.LOGGER.info("[lte] esb: button removed at {}; {} button(s) left on platform {}, still engaged", new Object[]{pos, engaged.buttons.size(), engaged.platformId});
            } else if (player == null) {
               state.remove(engaged);
               MinecraftServer removedServer = world.getServer();
               if (removedServer != null) {
                  XiamenEsbNet.cleared(removedServer, engaged.dimension, engaged.platformId);
               }

               LteLog.LOGGER.warn("[lte] esb: last button removed without a player; {} train(s) stay stopped", engaged.trains.size());
            } else {
               release(player, world, engaged);
            }
         }
      }
   }

   public static void tick(MinecraftServer server) {
      XiamenEsbState state = XiamenEsbState.get(server);
      if (!state.isEmpty() || !PENDING.isEmpty()) {
         ++tickCounter;
         retryPending(server, state);
         if (!state.isEmpty() && tickCounter % 60 == 0) {
            for(XiamenEsbState.Engagement engagement : new ArrayList<XiamenEsbState.Engagement>(state.all())) {
               ServerLevel world = server.getLevel(engagement.dimension);
               if (world != null && !pruneLostTrains(world, state, engagement)) {
                  for(BlockPos pos : engagement.buttons) {
                     if (world.hasChunk(pos.getX() >> 4, pos.getZ() >> 4) && XiamenEsbObjects.isButton(world.getBlockState(pos).getBlock())) {
                        world.playSound((Player)null, pos, XiamenEmergencyButton.bell(), SoundSource.BLOCKS, 1.4F, 1.0F);
                     }
                  }
               }
            }

         }
      }
   }

   private static boolean pruneLostTrains(ServerLevel world, XiamenEsbState state, XiamenEsbState.Engagement engagement) {
      if (engagement.trains.isEmpty()) {
         return false;
      } else if (tickCounter < 400) {
         return false;
      } else {
         Set<Long> alive = new HashSet();

         try {
            RailwayData data = RailwayData.getInstance(world);
            if (data == null || data.sidings == null) {
               return false;
            }

            for(Siding siding : data.sidings) {
               if (siding != null && EsbCompat.trainsOf(siding) != null) {
                  for(TrainServer train : EsbCompat.trainsOf(siding)) {
                     if (train != null) {
                        alive.add(train.id);
                     }
                  }
               }
            }
         } catch (Throwable var9) {
            LteLog.LOGGER.debug("[lte] esb: cannot list trains while pruning", var9);
            return false;
         }

         if (alive.isEmpty()) {
            return false;
         } else {
            List<Long> lost = new ArrayList();

            for(Long trainId : engagement.trains) {
               if (trainId != null && !alive.contains(trainId)) {
                  lost.add(trainId);
               }
            }

            if (lost.isEmpty()) {
               return false;
            } else {
               for(Long trainId : lost) {
                  engagement.trains.remove(trainId);
                  LteLog.LOGGER.info("[lte] esb: train {} no longer exists; dropped from platform {}", trainId, engagement.platformId);
               }

               state.touch();
               if (engagement.trains.isEmpty()) {
                  state.remove(engagement);
                  PENDING.remove(engagement.key());
                  MinecraftServer pruneServer = world.getServer();
                  if (pruneServer != null) {
                     XiamenEsbNet.cleared(pruneServer, engagement.dimension, engagement.platformId);
                  }

                  LteLog.LOGGER.info("[lte] esb: no train left for platform {}; engagement cleared", engagement.platformId);
                  return true;
               } else {
                  return false;
               }
            }
         }
      }
   }

   private static void release(ServerPlayer player, ServerLevel world, XiamenEsbState.Engagement engagement) {
      MinecraftServer server = world.getServer();
      if (server != null) {
         XiamenEsbState state = XiamenEsbState.get(server);
         String by = player.getName().getString();
         UUID uuid = player.getUUID();
         PENDING.remove(engagement.key());
         List<Long> trains = new ArrayList(engagement.trains);

         for(Long trainId : trains) {
            if (trainId != null) {
               EsbCompat.Result result = execute(player, world, trainId, EsbCompat.Action.RESUME, by);
               if (result == null || !result.ok()) {
                  if (needsRetry(result)) {
                     enqueue(engagement.key(), new XiamenEsbDispatch.Pending(trainId, EsbCompat.Action.RESUME, uuid, by));
                  } else {
                     logRejected(trainId, EsbCompat.Action.RESUME, result);
                  }
               }
            }
         }

         state.remove(engagement);
         XiamenEsbNet.cleared(server, engagement.dimension, engagement.platformId);
         int queued = pendingCount(engagement.key());
         LteLog.LOGGER.info("[lte] esb released at {} platform={} ({} train(s) resumed, {} queued)", new Object[]{world.dimension().location(), engagement.platformId, trains.size(), queued});
      }
   }

   private static void retryPending(MinecraftServer server, XiamenEsbState state) {
      if (!PENDING.isEmpty()) {
         Iterator<Entry<XiamenEsbState.Key, Deque<XiamenEsbDispatch.Pending>>> it = PENDING.entrySet().iterator();

         while(it.hasNext()) {
            Entry<XiamenEsbState.Key, Deque<XiamenEsbDispatch.Pending>> entry = (Entry)it.next();
            XiamenEsbState.Key key = (XiamenEsbState.Key)entry.getKey();
            Deque<XiamenEsbDispatch.Pending> queue = (Deque)entry.getValue();
            ServerLevel world = server.getLevel(key.dimension());
            if (world == null) {
               it.remove();
            } else {
               XiamenEsbDispatch.Pending pending = (XiamenEsbDispatch.Pending)queue.peek();
               if (pending == null) {
                  it.remove();
               } else {
                  ServerPlayer player = resolvePlayer(server, pending.by());
                  if (player == null) {
                     if (!server.getPlayerList().getPlayers().isEmpty()) {
                        queue.poll();
                        logRejected(pending.trainId(), pending.action(), (EsbCompat.Result)null);
                     }
                  } else {
                     EsbCompat.Result result = execute(player, world, pending.trainId(), pending.action(), pending.byName());
                     if (result != null) {
                        if (result.ok()) {
                           queue.poll();
                           if (pending.action() == EsbCompat.Action.EMERGENCY_STOP) {
                              XiamenEsbState.Engagement engagement = state.find(key.dimension(), key.platformId());
                              if (engagement != null && engagement.trains.add(pending.trainId())) {
                                 state.touch();
                              }
                           }
                        } else if (!needsRetry(result)) {
                           queue.poll();
                           logRejected(pending.trainId(), pending.action(), result);
                        }

                        if (queue.isEmpty()) {
                           it.remove();
                        }
                     }
                  }
               }
            }
         }

      }
   }

   private static ServerPlayer resolvePlayer(MinecraftServer server, UUID uuid) {
      if (uuid != null) {
         ServerPlayer player = server.getPlayerList().getPlayer(uuid);
         if (player != null) {
            return player;
         }
      }

      List<ServerPlayer> online = server.getPlayerList().getPlayers();
      return online.isEmpty() ? null : (ServerPlayer)online.get(0);
   }

   private static EsbCompat.Result execute(ServerPlayer player, ServerLevel world, long trainId, EsbCompat.Action action, String by) {
      try {
         return EsbCompat.execute(player, world, trainId, action, 0L, by, false);
      } catch (LinkageError var7) {
         if (!dispatchMissing) {
            dispatchMissing = true;
            LteLog.LOGGER.warn("[lte] esb: MTR without mtr.dispatch (need 3.6.7+); emergency stop disabled", var7);
         }

         return null;
      } catch (Throwable var8) {
         LteLog.LOGGER.warn("[lte] esb: train {} {} failed", new Object[]{trainId, action, var8});
         return null;
      }
   }

   private static boolean needsRetry(EsbCompat.Result result) {
      if (result == null) {
         return false;
      } else {
         EsbCompat.Status status = result.status();
         return status == EsbCompat.Status.RATE_LIMITED || status == EsbCompat.Status.SERVER_ERROR;
      }
   }

   private static void logRejected(long trainId, EsbCompat.Action action, EsbCompat.Result result) {
      LteLog.LOGGER.warn("[lte] esb: train {} {} rejected: {}", new Object[]{trainId, action, result == null ? "exception" : String.valueOf(result.status()) + " " + result.detail()});
   }

   private static void enqueue(XiamenEsbState.Key key, XiamenEsbDispatch.Pending pending) {
      ((Deque)PENDING.computeIfAbsent(key, (k) -> new ArrayDeque())).add(pending);
   }

   private static int pendingCount(XiamenEsbState.Key key) {
      Deque<XiamenEsbDispatch.Pending> queue = (Deque)PENDING.get(key);
      return queue == null ? 0 : queue.size();
   }

   private static List<XiamenEsbDispatch.Hit> findTrainsOnPlatforms(ServerLevel world, XiamenEsbStations.Resolved resolved) {
      List<XiamenEsbDispatch.Hit> hits = new ArrayList();

      RailwayData data;
      try {
         data = RailwayData.getInstance(world);
      } catch (Throwable var14) {
         LteLog.LOGGER.warn("[lte] esb: RailwayData unavailable", var14);
         return hits;
      }

      if (data != null && data.sidings != null) {
         Map<Long, String> nameById = new HashMap();
         if (data.routes != null) {
            for(Route route : data.routes) {
               if (route != null) {
                  nameById.put(route.id, route.name);
               }
            }
         }

         Set<Long> platformIds = resolved.platformIds();
         Set<UUID> platformRails = resolved.platformRails();

         for(Siding siding : data.sidings) {
            if (siding != null && EsbCompat.trainsOf(siding) != null) {
               for(TrainServer train : EsbCompat.trainsOf(siding)) {
                  if (train != null && train.isOnRoute() && routePassesPlatform(train.path, platformIds, platformRails)) {
                     String name = null;

                     try {
                        name = (String)nameById.get(EsbCompat.routeIdOf(train));
                     } catch (Throwable var13) {
                     }

                     hits.add(new XiamenEsbDispatch.Hit(train.id, name == null ? "" : name));
                  }
               }
            }
         }

         return hits;
      } else {
         return hits;
      }
   }

   private static boolean routePassesPlatform(List<PathData> path, Set<Long> platformIds, Set<UUID> platformRails) {
      if (path != null && !path.isEmpty()) {
         for(PathData segment : path) {
            if (XiamenEsbStations.onPlatform(segment, platformIds, platformRails)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static Set<BlockPos> discoverButtons(ServerLevel world, XiamenEsbStations.Resolved resolved, BlockPos seed) {
      Set<BlockPos> found = new LinkedHashSet();
      found.add(seed.immutable());
      if (XiamenEsbObjects.block() == null && XiamenEsbObjects.line1Block() == null) {
         return found;
      } else {
         long platformId = resolved.platformId();
         Station station = resolved.station();
         int minX;
         int maxX;
         int minZ;
         int maxZ;
         if (station != null && AreaBase.nonNullCorners(station)) {
            int x1 = Math.min(station.corner1.getA(), station.corner2.getA());
            int x2 = Math.max(station.corner1.getA(), station.corner2.getA());
            int z1 = Math.min(station.corner1.getB(), station.corner2.getB());
            int z2 = Math.max(station.corner1.getB(), station.corner2.getB());
            int cx = (x1 + x2) / 2;
            int cz = (z1 + z2) / 2;
            minX = Math.max(cx - 48, x1 - 8);
            maxX = Math.min(cx + 48, x2 + 8);
            minZ = Math.max(cz - 48, z1 - 8);
            maxZ = Math.min(cz + 48, z2 + 8);
         } else {
            minX = seed.getX() - 32;
            maxX = seed.getX() + 32;
            minZ = seed.getZ() - 32;
            maxZ = seed.getZ() + 32;
         }

         int minY = seed.getY() - 12;
         int maxY = seed.getY() + 12;

         try {
            RailwayData data = RailwayData.getInstance(world);

            for(BlockPos platform : XiamenEsbStations.platformPositions(data, resolved.platformIds())) {
               minY = Math.min(minY, platform.getY() - 6);
               maxY = Math.max(maxY, platform.getY() + 6);
            }
         } catch (Throwable var23) {
            LteLog.LOGGER.debug("[lte] esb: platform heights unavailable for the button scan", var23);
         }

         minY = Math.max(world.getMinBuildHeight(), minY);
         maxY = Math.min(world.getMaxBuildHeight() - 1, maxY);
         int budget = 400000;

         for(int x = minX; x <= maxX; x += 16) {
            for(int z = minZ; z <= maxZ; z += 16) {
               if (world.hasChunk(x >> 4, z >> 4)) {
                  int xEnd = Math.min(x + 15, maxX);
                  int zEnd = Math.min(z + 15, maxZ);

                  for(int bx = x; bx <= xEnd; ++bx) {
                     for(int bz = z; bz <= zEnd; ++bz) {
                        for(int by = minY; by <= maxY; ++by) {
                           --budget;
                           if (budget <= 0) {
                              LteLog.LOGGER.warn("[lte] esb: button scan hit the budget; other ESB buttons may be missed");
                              return found;
                           }

                           BlockPos candidate = new BlockPos(bx, by, bz);
                           if (XiamenEsbObjects.isButton(world.getBlockState(candidate).getBlock())) {
                              XiamenEsbStations.Resolved other = XiamenEsbStations.resolve(world, candidate);
                              if (other != null && other.platformId() == platformId) {
                                 found.add(candidate);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         return found;
      }
   }

   private static String routeNames(List<XiamenEsbDispatch.Hit> hits) {
      Set<String> names = new LinkedHashSet();

      for(XiamenEsbDispatch.Hit hit : hits) {
         String name = hit.routeName();
         if (name != null && !name.isBlank()) {
            names.add(name);
         }
      }

      return names.isEmpty() ? "\u6682\u65e0" : String.join("\u3001", names);
   }

   private static String alertText(String stationName, String platformName, String routes) {
      return "\u3010" + locationLabel(stationName, platformName) + "\u3011\u5df2\u5b9e\u65bd\u7d27\u6025\u505c\u8f66\uff0c\u53d7\u5f71\u54cd\u7ebf\u8def\uff1a" + (routes != null && !routes.isBlank() ? routes : "\u6682\u65e0") + "\uff0c\u7b49\u5f85\u624b\u52a8\u6062\u590d";
   }

   private static String locationLabel(String stationName, String platformName) {
      String station = stationName == null ? "" : stationName;
      String platform = platformName == null ? "" : platformName;
      return !platform.isBlank() && !platform.equals(station) ? station + platform : station;
   }

   public static String rebuildAlertText(MinecraftServer server, XiamenEsbState.Engagement engagement) {
      if (engagement == null) {
         return "";
      } else if (engagement.dispatchUnsupported) {
         return "\u7d27\u6025\u505c\u8f66\u9700\u8981 MTR 3.6.7 \u53ca\u4ee5\u4e0a\u7684\u8c03\u5ea6\u63a5\u53e3\uff0c\u5f53\u524d MTR \u7248\u672c\u4e0d\u652f\u6301";
      } else {
         String routes = "\u6682\u65e0";

         try {
            ServerLevel world = server == null ? null : server.getLevel(engagement.dimension);
            if (world != null && !engagement.buttons.isEmpty()) {
               XiamenEsbStations.Resolved resolved = XiamenEsbStations.resolve(world, (BlockPos)engagement.buttons.iterator().next());
               if (resolved != null) {
                  routes = routeNames(findTrainsOnPlatforms(world, resolved));
               }
            }
         } catch (Throwable var5) {
            LteLog.LOGGER.debug("[lte] esb: cannot rebuild alert text for platform {}", engagement.platformId, var5);
         }

         return alertText(engagement.stationName, engagement.platformName, routes);
      }
   }

   public static boolean isAnyEngaged(@Nullable MinecraftServer server) {
      return server != null && !XiamenEsbState.get(server).isEmpty();
   }

   private static record Hit(long trainId, String routeName) {
   }

   private static record Pending(long trainId, EsbCompat.Action action, UUID by, String byName) {
   }
}
