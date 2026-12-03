package com.lucidaps.xmas.utils;

import org.bukkit.Chunk;
import org.bukkit.Location;
import java.util.UUID;

public class LocationUtils {
    public record ChunkKey(UUID world, int x, int z) {}

    public static ChunkKey getChunkKey(Chunk chunk) {
        return new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
    }

    public static ChunkKey getChunkKey(Location location) {
        return new ChunkKey(location.getWorld().getUID(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }
}
