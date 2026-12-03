package com.lucidaps.xmas;

import org.bukkit.*;
import org.bukkit.FireworkEffect.Type;
import org.bukkit.block.*;
import org.bukkit.block.data.Rotatable;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.Vector;

import java.util.*;

public class MagicTree {
    private static final Map<Block, MagicTree> blockAssociation = new HashMap<>();
    static final NamespacedKey PRESENT_TREE = new NamespacedKey(Main.getInstance(), "present_tree");
    private static final BlockFace[] ROTATIONS = {BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST};
    private final UUID owner;
    private final Location location;
    private final UUID treeuid;
    TreeLevel level;
    private Map<Material, Integer> levelupRequirements;
    private Map<Block, Material> blocks;
    private boolean built;
    private boolean checkOnLoad = true;
    private long presentTicks;
    private int scheduledPresents;

    public MagicTree(UUID owner, TreeLevel level, Location location) {
        this(owner, UUID.randomUUID(), level, location, level.getLevelupRequirements(), 0, 0, false);
    }

    MagicTree(UUID owner, UUID uid, TreeLevel level, Location location, Map<Material, Integer> requirements,
              long presentTicks, int scheduledPresents, boolean built) {
        this.owner = owner;
        this.treeuid = uid;
        this.level = level;
        this.location = location;
        this.levelupRequirements = new HashMap<>(requirements);
        this.presentTicks = Math.max(0, presentTicks);
        this.scheduledPresents = Math.clamp(scheduledPresents, 0, 8);
        this.blocks = level.getStructureTemplate().footprint(location);
        this.built = built;
    }

    public static MagicTree getTreeByBlock(Block block) {
        MagicTree tree = blockAssociation.get(block);
        return tree != null && tree.built && tree.matches(block) ? tree : null;
    }

    public static boolean isBlockBelongs(Block block) {
        return getTreeByBlock(block) != null;
    }

    private boolean matches(Block block) {
        return block.getY() < location.getBlockY() || block.getType() == blocks.get(block);
    }

    public UUID getOwner() { return owner; }
    public TreeLevel getLevel() { return level; }
    public Location getLocation() { return location; }
    public Map<Material, Integer> getLevelupRequirements() { return levelupRequirements; }
    public UUID getTreeUID() { return treeuid; }
    public long getPresentTicks() { return presentTicks; }
    public int getScheduledPresents() { return scheduledPresents; }
    boolean isBuilt() { return built; }

    private static boolean loaded(Block block) {
        return block.getWorld().isChunkLoaded(block.getX() >> 4, block.getZ() >> 4);
    }

    boolean attach() {
        if (blocks.isEmpty() || blocks.keySet().stream().anyMatch(blockAssociation::containsKey)) return false;
        blocks.keySet().forEach(b -> blockAssociation.put(b, this));
        return true;
    }

    void detach() {
        blocks.keySet().forEach(b -> blockAssociation.remove(b, this));
    }

    // A legacy shutdown or an interrupted world save can leave the YAML ahead of the chunk data.
    void restoreIfLoaded() {
        if (checkOnLoad && canPlace(blocks, true)) {
            boolean migrated = !built;
            place(blocks);
            if (migrated) save();
            spawnScheduledPresents();
        }
    }

    private boolean canPlace(Map<Block, Material> footprint, boolean restoring) {
        if (footprint.isEmpty()) return false;
        for (var entry : footprint.entrySet()) {
            Block block = entry.getKey();
            MagicTree associated = blockAssociation.get(block);
            if (!loaded(block) || (associated != null && associated != this)) return false;
            if (block.getY() < location.getBlockY()) continue; // Leave the original soil intact.
            Material actual = block.getType();
            if (actual.isAir() || (built && actual == blocks.get(block))) continue;
            if (restoring && actual == entry.getValue()) continue;
            if (!built && entry.getValue() == Material.SPRUCE_SAPLING && actual == Material.SPRUCE_SAPLING) continue;
            return false;
        }
        return true;
    }

    boolean plant() {
        if (!canPlace(blocks, false) || !attach()) return false;
        place(blocks);
        return true;
    }

    private void place(Map<Block, Material> footprint) {
        for (var entry : footprint.entrySet()) {
            Block block = entry.getKey();
            if (block.getY() < location.getBlockY()) continue;
            if (block.getType() != entry.getValue()) block.setType(entry.getValue(), false);
            if (entry.getValue() == Material.SPRUCE_LEAVES && block.getBlockData() instanceof Leaves leaves && !leaves.isPersistent()) {
                leaves.setPersistent(true);
                block.setBlockData(leaves, false);
            }
        }
        built = true;
        checkOnLoad = false;
    }

    public boolean grow(Material material) {
        Integer needed = levelupRequirements.get(material);
        if (!built || needed == null) return false;
        if (needed == 1) levelupRequirements.remove(material);
        else levelupRequirements.put(material, needed - 1);
        save();
        var viewers = nearbyViewers();
        for (var entry : blocks.entrySet()) {
            if (entry.getValue() == Material.SPRUCE_LEAVES || entry.getValue() == Material.SPRUCE_SAPLING) {
                Effects.GROW.playEffect(entry.getKey().getLocation(), viewers);
            }
        }
        location.getWorld().playSound(location, Sound.ENTITY_PLAYER_LEVELUP, 1, Main.RANDOM.nextFloat() + 0.2f);
        return true;
    }

    public void update() {
        long delay = level.getGiftDelay();
        if (!built || delay <= 0 || !Main.presentsEnabled()) return;
        presentTicks -= Main.updatePeriod();
        if (presentTicks <= 0) {
            spawnScheduledPresents();
            spawnPresent();
            presentTicks = Math.max(1, (long) (delay * (0.75 + Main.RANDOM.nextDouble() * 0.5)));
        }
        save();
    }

    private Collection<Player> nearbyViewers() {
        return location.getNearbyPlayers(ParticleContainer.RANGE + level.getTreeHeight() + 3);
    }

    public void playParticles() {
        if (!built || !loaded(location.getBlock())) return;
        Collection<Player> viewers = nearbyViewers();
        if (viewers.isEmpty()) return;
        for (var entry : blocks.entrySet()) {
            Block block = entry.getKey();
            ParticleContainer effect = switch (entry.getValue()) {
                case SPRUCE_LEAVES -> level.getSwagEffect();
                case SPRUCE_LOG -> level.getBodyEffect();
                default -> null;
            };
            if (effect != null && loaded(block) && matches(block)) effect.playEffect(block.getLocation(), viewers);
        }
        if (level.getAmbientEffect() != null) {
            level.getAmbientEffect().playEffect(location.clone().add(0, level.getTreeHeight(), 0), viewers);
        }
    }

    public boolean canLevelUp() { return levelupRequirements.isEmpty(); }

    public boolean tryLevelUp() {
        if (!built || !canLevelUp() || !level.hasNext()) return false;
        TreeLevel next = level.getNextLevel();
        var footprint = next.getStructureTemplate().footprint(location);
        if (!canPlace(footprint, false)) return false;
        for (Block block : blocks.keySet()) {
            if (!footprint.containsKey(block) && matches(block)) block.setType(Material.AIR, false);
        }
        detach();
        blocks = footprint;
        level = next;
        levelupRequirements = new HashMap<>(level.getLevelupRequirements());
        attach();
        place(blocks);
        save();
        for (int i = 0; i < 4; i++) {
            Firework fw = location.getWorld().spawn(location.clone().add(new Vector(-3 + Main.RANDOM.nextInt(6), 3, -3 + Main.RANDOM.nextInt(6))), Firework.class);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().trail(true).withColor(Color.RED).withFade(Color.LIME).withFlicker().with(Type.BURST).build());
            fw.setFireworkMeta(meta);
            fw.setMetadata("nodamage", new FixedMetadataValue(Main.getInstance(), true));
        }
        return true;
    }

    void unbuild() {
        for (Block block : blocks.keySet()) {
            if (block.getY() >= location.getBlockY() && matches(block)) block.setType(Material.AIR, false);
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block block = location.getBlock().getRelative(dx, 0, dz);
                if (ownsPresent(block)) block.setType(Material.AIR, false);
            }
        }
    }

    boolean ownsPresent(Block block) {
        return block.getWorld().equals(location.getWorld()) && block.getY() == location.getBlockY()
                && Math.abs(block.getX() - location.getBlockX()) <= 1 && Math.abs(block.getZ() - location.getBlockZ()) <= 1
                && block.getType() == Material.PLAYER_HEAD && block.getState() instanceof Skull skull
                && treeuid.toString().equals(skull.getPersistentDataContainer().get(PRESENT_TREE, PersistentDataType.STRING));
    }

    public void spawnPresent() {
        if (!built || !Main.presentsEnabled()) return;
        if (!loaded(location.getBlock())) {
            scheduledPresents = Math.min(8, scheduledPresents + 1);
            save();
        } else {
            placePresent();
        }
    }

    private boolean placePresent() {
        Block base = location.getBlock();
        List<Block> candidates = new ArrayList<>(8);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                Block block = base.getRelative(dx, 0, dz);
                if (loaded(block) && block.getType().isAir() && !blockAssociation.containsKey(block)) candidates.add(block);
            }
        }
        if (candidates.isEmpty()) return false;
        var profile = Bukkit.createPlayerProfile(UUID.randomUUID());
        PlayerTextures textures = profile.getTextures();
        var heads = Main.getHeads();
        textures.setSkin(heads.get(Main.RANDOM.nextInt(heads.size())));
        profile.setTextures(textures);

        Block block = candidates.get(Main.RANDOM.nextInt(candidates.size()));
        block.setType(Material.PLAYER_HEAD, false);
        Skull skull = (Skull) block.getState();
        Rotatable rotation = (Rotatable) skull.getBlockData();
        rotation.setRotation(ROTATIONS[Main.RANDOM.nextInt(ROTATIONS.length)]);
        skull.setBlockData(rotation);
        skull.setOwnerProfile(profile);
        skull.getPersistentDataContainer().set(PRESENT_TREE, PersistentDataType.STRING, treeuid.toString());
        return skull.update(false, false);
    }

    public void spawnScheduledPresents() {
        if (!built || scheduledPresents == 0 || !Main.inProgress || !Main.presentsEnabled() || !loaded(location.getBlock())) return;
        while (scheduledPresents > 0 && placePresent()) {
            scheduledPresents--;
            save();
        }
    }

    public void save() { TreeSerializer.markDirty(this); }

    public void end() {
        Block root = location.getBlock();
        boolean canPlaceChest = root.getType().isAir() || matches(root);
        XMas.removeTree(this);
        if (!Main.resourceBack) return;

        Map<Material, Integer> refund = new EnumMap<>(Material.class);
        refund.put(Material.DIAMOND, 4);
        refund.put(Material.EMERALD, 1);
        for (TreeLevel paid = TreeLevel.SAPLING; paid != level; paid = paid.getNextLevel()) {
            paid.getLevelupRequirements().forEach((material, count) -> refund.merge(material, count, Integer::sum));
        }
        level.getLevelupRequirements().forEach((material, total) -> {
            int contributed = total - levelupRequirements.getOrDefault(material, 0);
            if (contributed > 0) refund.merge(material, contributed, Integer::sum);
        });

        Inventory chest = null;
        if (canPlaceChest) {
            root.setType(Material.CHEST);
            chest = ((Chest) root.getState()).getBlockInventory();
        }
        for (var entry : refund.entrySet()) {
            int remaining = entry.getValue();
            while (remaining > 0) {
                int count = Math.min(remaining, entry.getKey().getMaxStackSize());
                ItemStack stack = new ItemStack(entry.getKey(), count);
                if (chest == null) location.getWorld().dropItemNaturally(location, stack);
                else chest.addItem(stack).values().forEach(item -> location.getWorld().dropItemNaturally(location, item));
                remaining -= count;
            }
        }
    }
}
