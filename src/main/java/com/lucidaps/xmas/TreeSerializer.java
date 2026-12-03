package com.lucidaps.xmas;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.logging.Level;

class TreeSerializer {
    private static Path file;
    private static YamlConfiguration data;
    private static final Set<MagicTree> dirty = new HashSet<>();
    private static boolean changed;
    private static CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);

    static void open(Main plugin) {
        file = plugin.getDataFolder().toPath().resolve("trees.yml");
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file.toFile());
        } catch (IOException | InvalidConfigurationException ex) {
            throw new IllegalStateException("Cannot read trees.yml", ex);
        }
        data = loaded;
        dirty.clear();
        changed = false;
    }

    static void loadTrees(Main plugin, World world) {
        ConfigurationSection trees = data.getConfigurationSection("trees");
        if (trees == null) return;
        for (String id : trees.getKeys(false)) {
            ConfigurationSection record = trees.getConfigurationSection(id);
            if (record == null || !world.getName().equals(record.getString("loc.world"))) continue;
            try {
                UUID uid = UUID.fromString(id);
                if (XMas.getTree(uid) != null) continue;
                TreeLevel level = TreeLevel.fromString(record.getString("level"));
                var loc = new Location(world, record.getInt("loc.x"), record.getInt("loc.y"), record.getInt("loc.z"));
                long ticks = record.getLong("present_ticks", record.getLong("present_counter") * Main.updatePeriod());
                var tree = new MagicTree(UUID.fromString(record.getString("owner")), uid, level, loc,
                        requirements(record.getConfigurationSection("levelup")), ticks,
                        record.getInt("scheduled_presents"), record.getBoolean("structure_present"));
                XMas.restoreTree(tree);
            } catch (RuntimeException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not load tree " + id + " in " + world.getName(), ex);
            }
        }
    }

    static Map<Material, Integer> requirements(ConfigurationSection section) {
        Map<Material, Integer> result = new EnumMap<>(Material.class);
        if (section == null) return result;
        for (String key : section.getKeys(false)) {
            Material material = Material.matchMaterial(key);
            if (material == null || !material.isItem() || material.isAir() || !section.isInt(key) || section.getInt(key) <= 0) {
                throw new IllegalArgumentException("Invalid material or quantity at " + section.getCurrentPath() + "." + key);
            }
            result.put(material, section.getInt(key));
        }
        return result;
    }

    static void markDirty(MagicTree tree) { dirty.add(tree); }

    private static void snapshot(MagicTree tree) {
        ConfigurationSection record = data.createSection("trees." + tree.getTreeUID());
        record.set("owner", tree.getOwner().toString());
        record.set("level", tree.getLevel().getLevelName());
        Location loc = tree.getLocation();
        record.set("loc.world", loc.getWorld().getName());
        record.set("loc.x", loc.getBlockX());
        record.set("loc.y", loc.getBlockY());
        record.set("loc.z", loc.getBlockZ());
        ConfigurationSection costs = record.createSection("levelup");
        tree.getLevelupRequirements().forEach((material, count) -> costs.set(material.name(), count));
        record.set("present_ticks", tree.getPresentTicks());
        record.set("scheduled_presents", tree.getScheduledPresents());
        record.set("structure_present", tree.isBuilt());
        changed = true;
    }

    static void beforeUnload(MagicTree tree) {
        if (dirty.remove(tree)) snapshot(tree);
    }

    static void removeTree(MagicTree tree) {
        dirty.remove(tree);
        data.set("trees." + tree.getTreeUID(), null);
        changed = true;
    }

    // Only immutable YAML text crosses the thread boundary. Writes are serialized, including shutdown.
    static void flush(boolean shutdown) {
        if (data == null || (!shutdown && !pending.isDone())) return;
        try {
            pending.join();
        } catch (CompletionException ex) {
            Main.getInstance().getLogger().log(Level.SEVERE, "Tree save failed, retrying", ex.getCause());
            changed = true;
        }
        for (MagicTree tree : dirty) snapshot(tree);
        dirty.clear();
        if (!changed) return;
        String yaml = data.saveToString();
        Path target = file;
        pending = CompletableFuture.runAsync(() -> write(target, yaml));
        changed = false;
        if (shutdown) pending.join();
    }

    private static void write(Path target, String yaml) {
        try {
            Path tmp = Files.createTempFile(target.getParent(), "trees-", ".tmp");
            try {
                Files.writeString(tmp, yaml);
                try {
                    Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
