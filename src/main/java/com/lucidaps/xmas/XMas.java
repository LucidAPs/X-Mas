package com.lucidaps.xmas;

import com.lucidaps.xmas.utils.LocationUtils;
import com.lucidaps.xmas.utils.LocationUtils.ChunkKey;
import com.lucidaps.xmas.utils.TextUtils;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Skull;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

import static com.lucidaps.xmas.Main.RANDOM;

class XMas {
    private static final Map<UUID, MagicTree> trees = new HashMap<>();
    private static final Map<ChunkKey, List<MagicTree>> byChunk = new HashMap<>();
    static ItemStack XMAS_CRYSTAL;

    static boolean createMagicTree(Player player, Location loc) {
        MagicTree tree = new MagicTree(player.getUniqueId(), TreeLevel.SAPLING, loc);
        if (!tree.plant()) return false;
        register(tree);
        tree.save();
        return true;
    }

    static void restoreTree(MagicTree tree) {
        if (!tree.attach()) throw new IllegalStateException("Invalid or overlapping tree footprint at " + tree.getLocation());
        register(tree);
        tree.restoreIfLoaded();
        tree.spawnScheduledPresents();
    }

    private static void register(MagicTree tree) {
        trees.put(tree.getTreeUID(), tree);
        byChunk.computeIfAbsent(LocationUtils.getChunkKey(tree.getLocation()), key -> new ArrayList<>()).add(tree);
    }

    static Collection<MagicTree> getAllTrees() { return trees.values(); }

    static void chunkLoaded(Chunk chunk) {
        ChunkKey center = LocationUtils.getChunkKey(chunk);
        // A tree's canopy and gift slots can extend into a neighboring chunk.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                var key = new ChunkKey(center.world(), center.x() + dx, center.z() + dz);
                for (MagicTree tree : byChunk.getOrDefault(key, List.of())) {
                    tree.restoreIfLoaded();
                    tree.spawnScheduledPresents();
                }
            }
        }
    }

    private static void unregister(MagicTree tree) {
        tree.detach();
        trees.remove(tree.getTreeUID());
        ChunkKey key = LocationUtils.getChunkKey(tree.getLocation());
        List<MagicTree> list = byChunk.get(key);
        list.remove(tree);
        if (list.isEmpty()) byChunk.remove(key);
    }

    static void unloadWorld(World world) {
        for (MagicTree tree : List.copyOf(trees.values())) {
            if (tree.getLocation().getWorld().equals(world)) {
                TreeSerializer.beforeUnload(tree);
                unregister(tree);
            }
        }
    }

    static void removeTree(MagicTree tree) {
        tree.unbuild();
        TreeSerializer.removeTree(tree);
        unregister(tree);
    }

    static boolean processPresent(Block block, Player player) {
        if (block.getType() != Material.PLAYER_HEAD || !(block.getState() instanceof Skull skull)) return false;
        String id = skull.getPersistentDataContainer().get(MagicTree.PRESENT_TREE, PersistentDataType.STRING);
        if (id == null) return false;
        MagicTree tree;
        try {
            tree = trees.get(UUID.fromString(id));
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (tree == null || !tree.ownsPresent(block)) return false;
        if (Main.gifts.isEmpty()) return true; // Keep it claimable after the gift list is repaired.
        boolean lucky = !Main.LUCK_CHANCE_ENABLED || RANDOM.nextFloat() < Main.LUCK_CHANCE;
        ItemStack gift = lucky ? Main.gifts.get(RANDOM.nextInt(Main.gifts.size())).clone() : new ItemStack(Material.COAL);
        Location loc = block.getLocation();
        block.setType(Material.AIR, false);
        block.getWorld().dropItemNaturally(loc, gift);
        (lucky ? Effects.TREE_SWAG : Effects.SMOKE).playEffect(loc);
        TextUtils.sendMessage(player, lucky ? LocaleManager.GIFT_LUCK : LocaleManager.GIFT_FAIL);
        return true;
    }

    static List<MagicTree> getTreesPlayerOwn(Player player) {
        return trees.values().stream().filter(tree -> tree.getOwner().equals(player.getUniqueId())).toList();
    }

    static MagicTree getTree(UUID uid) { return trees.get(uid); }
}
