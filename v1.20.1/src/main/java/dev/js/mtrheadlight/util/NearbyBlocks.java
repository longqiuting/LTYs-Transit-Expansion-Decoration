package dev.js.mtrheadlight.util;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;

import java.util.function.Predicate;

/** Main-thread, inclusive box search. Never requests missing chunks or retains a world. */
public final class NearbyBlocks {
    private NearbyBlocks() {}

    @FunctionalInterface
    public interface Visitor {
        void visit(WorldChunk chunk, BlockPos pos, BlockState state);
    }

    public static void scan(World world, BlockPos center, int radius, int below, int above,
                            Predicate<BlockState> matches, Visitor visitor) {
        int minX = center.getX() - radius, maxX = center.getX() + radius;
        int minZ = center.getZ() - radius, maxZ = center.getZ() + radius;
        int minY = Math.max(world.getBottomY(), center.getY() - below);
        int maxY = Math.min(world.getTopY() - 1, center.getY() + above);
        if (minY > maxY) return;

        for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
            for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
                // Only the two-argument server override polls the ready chunk.
                // getWorldChunk(x,z,false) still waits for a pending FULL future.
                WorldChunk chunk = world.getChunkManager().getWorldChunk(cx, cz);
                if (chunk == null) continue;
                for (int sy = minY >> 4; sy <= maxY >> 4; sy++) {
                    ChunkSection section = chunk.getSection(world.sectionCoordToIndex(sy));
                    // A palette may still contain removed blocks. Always test the actual state too.
                    if (section.isEmpty() || !section.hasAny(matches)) continue;
                    int x0 = Math.max(cx << 4, minX), x1 = Math.min((cx << 4) + 15, maxX);
                    int z0 = Math.max(cz << 4, minZ), z1 = Math.min((cz << 4) + 15, maxZ);
                    int y0 = Math.max(sy << 4, minY), y1 = Math.min((sy << 4) + 15, maxY);
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
                                if (matches.test(state)) visitor.visit(chunk, new BlockPos(x, y, z), state);
                            }
                        }
                    }
                }
            }
        }
    }
}
