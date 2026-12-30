package dev.js.mtrheadlight.forge.platform;

import java.util.function.BiConsumer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.ChunkEvent;

public final class ClientDoors {
    private ClientDoors() {}

    public static void chunkLoad(BiConsumer<Level, LevelChunk> callback) {
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof Level level && level.isClientSide
                    && event.getChunk() instanceof LevelChunk chunk) callback.accept(level, chunk);
        });
    }
}
