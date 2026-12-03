package com.lucidaps.xmas;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class StructureTemplate {
    private final Map<Vector, Material> structure;

    public StructureTemplate(Map<Vector, Material> structure) {
        this.structure = Map.copyOf(structure);
    }

    public Set<Vector> getAllLocations() {
        return structure.keySet();
    }

    Map<Block, Material> footprint(Location base) {
        World world = base.getWorld();
        Map<Block, Material> blocks = new HashMap<>();
        for (var entry : structure.entrySet()) {
            Vector offset = entry.getKey();
            int y = base.getBlockY() + offset.getBlockY();
            if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
                return Map.of();
            }
            Block block = world.getBlockAt(base.getBlockX() + offset.getBlockX(), y,
                    base.getBlockZ() + offset.getBlockZ());
            blocks.put(block, entry.getValue());
        }
        return blocks;
    }
}
