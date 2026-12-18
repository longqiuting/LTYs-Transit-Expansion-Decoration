package dev.js.mtrheadlight.forge.platform;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;

/**
 * 双端安全的 Forge 事件 shim（Fabric {@code ServerTickEvents} /
 * {@code ServerChunkEvents} / {@code ServerLifecycleEvents} /
 * {@code PlayerBlockBreakEvents} 的等价物）。
 *
 * <p>只引用专用服务端也存在的类；客户端专属事件放在 {@link Ticks} / {@link Hud}。
 * 由 {@code LtedForge} 构造阶段调用一次 {@link #install()} 挂事件总线。
 */
public final class ServerEvents {

    @FunctionalInterface
    public interface TickListener {
        void onServerTick(MinecraftServer server);
    }

    @FunctionalInterface
    public interface WorldTickListener {
        void onWorldTick(ServerLevel world);
    }

    @FunctionalInterface
    public interface ChunkLoadListener {
        void onChunkLoad(Level world, LevelChunk chunk);
    }

    @FunctionalInterface
    public interface ServerStoppedListener {
        void onServerStopped(MinecraftServer server);
    }

    @FunctionalInterface
    public interface BlockBreakGuard {
        /** 返回 false 取消破坏（对应 Fabric {@code PlayerBlockBreakEvents.BEFORE} 返回 false）。 */
        boolean allow(Level world, Player player, BlockPos pos, BlockState state, BlockEntity entity);
    }

    private static final List<TickListener> SERVER_TICK = new ArrayList<>();
    private static final List<WorldTickListener> WORLD_TICK = new ArrayList<>();
    private static final List<ChunkLoadListener> CHUNK_LOAD = new ArrayList<>();
    private static final List<ServerStoppedListener> SERVER_STOPPED = new ArrayList<>();
    private static final List<BlockBreakGuard> BLOCK_BREAK = new ArrayList<>();
    private static boolean installed;

    private ServerEvents() {
    }

    /** {@code ServerTickEvents.END_SERVER_TICK.register(server -> ...)} */
    public static void serverTick(TickListener listener) {
        if (listener != null) {
            SERVER_TICK.add(listener);
        }
    }

    /** {@code ServerTickEvents.END_WORLD_TICK.register(world -> ...)} */
    public static void worldTick(WorldTickListener listener) {
        if (listener != null) {
            WORLD_TICK.add(listener);
        }
    }

    /** {@code ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> ...)} */
    public static void chunkLoad(ChunkLoadListener listener) {
        if (listener != null) {
            CHUNK_LOAD.add(listener);
        }
    }

    /** {@code ServerLifecycleEvents.SERVER_STOPPED.register(server -> ...)} */
    public static void serverStopped(ServerStoppedListener listener) {
        if (listener != null) {
            SERVER_STOPPED.add(listener);
        }
    }

    /** {@code PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, entity) -> ...)} */
    public static void blockBreak(BlockBreakGuard guard) {
        if (guard != null) {
            BLOCK_BREAK.add(guard);
        }
    }

    /** 由 {@code LtedForge} 构造阶段挂到 Forge 事件总线（mod 构造期只执行一次）。 */
    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        MinecraftForge.EVENT_BUS.addListener(ServerEvents::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(ServerEvents::onWorldTick);
        MinecraftForge.EVENT_BUS.addListener(ServerEvents::onChunkLoad);
        MinecraftForge.EVENT_BUS.addListener(ServerEvents::onServerStopped);
        MinecraftForge.EVENT_BUS.addListener(ServerEvents::onBlockBreak);
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SERVER_TICK.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (TickListener listener : SERVER_TICK) {
            try {
                listener.onServerTick(server);
            } catch (Throwable ignored) {
                // 单个监听器出错不能打断每 tick 的循环
            }
        }
    }

    private static void onWorldTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || WORLD_TICK.isEmpty()) {
            return;
        }
        if (!(event.level instanceof ServerLevel world)) {
            return;
        }
        for (WorldTickListener listener : WORLD_TICK) {
            try {
                listener.onWorldTick(world);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void onChunkLoad(ChunkEvent.Load event) {
        if (CHUNK_LOAD.isEmpty()) {
            return;
        }
        if (!(event.getLevel() instanceof Level world)) {
            return;
        }
        Object rawChunk = event.getChunk();
        LevelChunk chunk = rawChunk instanceof LevelChunk levelChunk ? levelChunk : null;
        if (chunk == null) {
            return;
        }
        for (ChunkLoadListener listener : CHUNK_LOAD) {
            try {
                listener.onChunkLoad(world, chunk);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        for (ServerStoppedListener listener : SERVER_STOPPED) {
            try {
                listener.onServerStopped(event.getServer());
            } catch (Throwable ignored) {
            }
        }
    }

    private static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (BLOCK_BREAK.isEmpty()) {
            return;
        }
        Level world = event.getLevel() instanceof Level level ? level : null;
        BlockPos pos = event.getPos();
        BlockState state = event.getState();
        BlockEntity entity = world == null ? null : world.getBlockEntity(pos);
        for (BlockBreakGuard guard : BLOCK_BREAK) {
            try {
                if (!guard.allow(world, event.getPlayer(), pos, state, entity)) {
                    event.setCanceled(true);
                    return;
                }
            } catch (Throwable ignored) {
            }
        }
    }
}
