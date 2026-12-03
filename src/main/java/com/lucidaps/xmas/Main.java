package com.lucidaps.xmas;

import com.lucidaps.xmas.utils.TextUtils;
import org.bukkit.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.*;

public class Main extends JavaPlugin implements Listener {
    static final Random RANDOM = new Random();
    static List<ItemStack> gifts = new ArrayList<>();
    static float LUCK_CHANCE;
    static boolean LUCK_CHANCE_ENABLED;
    static boolean resourceBack;
    static int MAX_TREE_COUNT;
    static boolean autoEnd;
    static long endTime;
    static boolean inProgress;
    private static int updateSpeed;
    private int particlesDelay;
    private static List<URL> heads = List.of();
    private static Main plugin;
    private FileConfiguration config;
    private BukkitTask magicTask;
    private BukkitTask particleTask;

    public static Main getInstance() { return plugin; }
    static List<URL> getHeads() { return heads; }
    static boolean presentsEnabled() { return !heads.isEmpty() && !gifts.isEmpty(); }
    static int updatePeriod() { return updateSpeed; }

    @Override
    public void onLoad() { plugin = this; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        for (String file : List.of("locales/default.yml", "locales/en.yml", "locales/ru.yml",
                "locales/ru_santa.yml", "locales/hu.yml", "trees.yml")) {
            if (!new File(getDataFolder(), file).exists()) saveResource(file, false);
        }
        applySettings(readSettings());
        TreeSerializer.open(this);
        for (World world : getServer().getWorlds()) TreeSerializer.loadTrees(this, world);
        getServer().getPluginManager().registerEvents(this, this);
        new Events().registerListener();
        XMasCommand.register(this);
        startTasks();
        getServer().getScheduler().runTaskTimer(this, () -> {
            for (MagicTree tree : XMas.getAllTrees()) tree.restoreIfLoaded();
            TreeSerializer.flush(false);
        }, 200L, 200L);
        TextUtils.sendConsoleMessage(LocaleManager.PLUGIN_ENABLED);
    }

    private FileConfiguration readSettings() {
        YamlConfiguration settings = new YamlConfiguration();
        try {
            settings.load(new File(getDataFolder(), "config.yml"));
        } catch (Exception ex) {
            throw new IllegalArgumentException("Cannot read config.yml", ex);
        }
        settings.setDefaults(Objects.requireNonNull(getConfig().getDefaults()));
        return settings;
    }

    private void applySettings(FileConfiguration settings) {
        long deadline = 0;
        boolean useDeadline = settings.getBoolean("core.holiday-ends.enabled");
        if (useDeadline) {
            try {
                var format = DateTimeFormatter.ofPattern("dd-MM-uuuu HH-mm-ss").withResolverStyle(ResolverStyle.STRICT);
                String date = settings.getString("core.holiday-ends.date", "").trim();
                // Old configs used SimpleDateFormat's 'kk' (24 means midnight on the given date).
                deadline = LocalDateTime.parse(date.replace(" 24-", " 00-"), format)
                        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            } catch (DateTimeException ex) {
                throw new IllegalArgumentException("Invalid core.holiday-ends.date. Expected dd-MM-yyyy HH-mm-ss.", ex);
            }
        }
        defineTreeLevels(settings);
        config = settings;
        inProgress = config.getBoolean("core.plugin-enabled", true);
        autoEnd = useDeadline;
        endTime = deadline;
        updateSpeed = positivePeriod("core.update-speed", 7);
        particlesDelay = positivePeriod("core.particles-delay", 35);
        resourceBack = config.getBoolean("core.holiday-ends.resource-back");
        MAX_TREE_COUNT = Math.max(0, config.getInt("core.tree-limit"));
        LUCK_CHANCE_ENABLED = config.getBoolean("xmas.luck.enabled");
        LUCK_CHANCE = Math.clamp(config.getInt("xmas.luck.chance"), 0, 100) / 100f;
        heads = new ArrayList<>();
        for (String value : config.getStringList("xmas.presents")) {
            try {
                URI uri = URI.create(value);
                if (!"textures.minecraft.net".equalsIgnoreCase(uri.getHost())
                        || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
                    throw new IllegalArgumentException("Expected a Minecraft skin URL");
                }
                heads.add(uri.toURL());
            } catch (IllegalArgumentException | IOException ex) {
                getLogger().warning("Skipping invalid gift texture: " + value);
            }
        }
        gifts = new ArrayList<>();
        for (String value : config.getStringList("xmas.gifts")) {
            ItemStack item = deserializeItem(value);
            if (item != null && !item.isEmpty()) gifts.add(item);
            else getLogger().warning("Skipping an invalid or empty xmas.gifts entry");
        }
        if (!presentsEnabled()) getLogger().warning("Gift spawning requires a valid texture and reward.");
        for (MagicTree tree : XMas.getAllTrees()) tree.level = TreeLevel.fromString(tree.getLevel().getLevelName());
        LocaleManager.loadLocale(config.getString("core.locale", "en"));
        registerCrystal();
    }

    private int positivePeriod(String path, int fallback) {
        int value = config.getInt(path);
        if (value > 0) return value;
        getLogger().warning("Using " + fallback + " ticks for invalid " + path);
        return fallback;
    }

    private void registerCrystal() {
        XMas.XMAS_CRYSTAL = new ItemMaker(Material.EMERALD, LocaleManager.CRYSTAL_NAME, LocaleManager.CRYSTAL_LORE).make();
        XMas.XMAS_CRYSTAL.editPersistentDataContainer(data -> data.set(Events.CRYSTAL,
                org.bukkit.persistence.PersistentDataType.BOOLEAN, true));
        NamespacedKey key = new NamespacedKey(this, "xmas");
        getServer().removeRecipe(key);
        ShapedRecipe recipe = new ShapedRecipe(key, XMas.XMAS_CRYSTAL).shape(" d ", "ded", " d ")
                .setIngredient('d', Material.DIAMOND).setIngredient('e', Material.EMERALD);
        if (!getServer().addRecipe(recipe)) throw new IllegalStateException("Could not register the Christmas crystal recipe");
    }

    private void startTasks() {
        if (magicTask != null) magicTask.cancel();
        if (particleTask != null) particleTask.cancel();
        magicTask = new MagicTask(this).runTaskTimer(this, 5, updateSpeed);
        particleTask = new PlayParticlesTask().runTaskTimer(this, 5, particlesDelay);
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) { TreeSerializer.loadTrees(this, event.getWorld()); }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.MONITOR)
    public void onWorldUnload(WorldUnloadEvent event) { XMas.unloadWorld(event.getWorld()); }

    public void reloadPluginConfig() {
        applySettings(readSettings());
        startTasks();
    }

    public void addGiftItem(ItemStack item) {
        String encoded = Base64.getEncoder().encodeToString(item.serializeAsBytes());
        List<String> entries = config.getStringList("xmas.gifts");
        entries.add(encoded);
        config.set("xmas.gifts", entries);
        saveSettings();
        gifts.add(item.clone());
    }

    public static ItemStack deserializeItem(String serializedItem) {
        try {
            Material material = Material.matchMaterial(serializedItem);
            if (material != null && material.isItem()) return new ItemStack(material);
            return ItemStack.deserializeBytes(Base64.getDecoder().decode(serializedItem));
        } catch (RuntimeException ex) {
            return null;
        }
    }

    @Override
    public void onDisable() {
        TreeSerializer.flush(true);
        for (World world : getServer().getWorlds()) XMas.unloadWorld(world);
        getServer().removeRecipe(new NamespacedKey(this, "xmas"));
    }

    private void saveSettings() {
        try {
            config.save(new File(getDataFolder(), "config.yml"));
        } catch (IOException ex) {
            throw new IllegalStateException("Could not save config.yml", ex);
        }
    }

    public void end() {
        if (!inProgress) return;
        inProgress = false;
        config.set("core.plugin-enabled", false);
        saveSettings();
        Bukkit.broadcastMessage(ChatColor.GREEN + LocaleManager.HAPPY_NEW_YEAR);
    }

    private void defineTreeLevels(FileConfiguration settings) {
        long sapling_delay = settings.getInt("xmas.tree-lvl.sapling.gift-cooldown") * 20L;
        long small_delay = settings.getInt("xmas.tree-lvl.small_tree.gift-cooldown") * 20L;
        long tree_delay = settings.getInt("xmas.tree-lvl.tree.gift-cooldown") * 20L;
        long magic_delay = settings.getInt("xmas.tree-lvl.magic_tree.gift-cooldown") * 20L;
        var saplingLevelUp = TreeSerializer.requirements(settings.getConfigurationSection("xmas.tree-lvl.sapling.lvlup"));
        var smallLevelUp = TreeSerializer.requirements(settings.getConfigurationSection("xmas.tree-lvl.small_tree.lvlup"));
        var treeLevelUp = TreeSerializer.requirements(settings.getConfigurationSection("xmas.tree-lvl.tree.lvlup"));

        TreeLevel.MAGIC_TREE = new TreeLevel("magic_tree", Effects.TREE_WHITE_AMBIENT, Effects.TREE_SWAG, null, null, magic_delay, Collections.emptyMap(), new StructureTemplate(new HashMap<Vector, Material>() {
            private static final long serialVersionUID = 1L;

            {
                put(new Vector(0, -1, 0), Material.GRASS_BLOCK);
                for (int i = 0; i <= 5; i++) {
                    put(new Vector(0, i, 0), Material.SPRUCE_LOG);
                    if (i >= 2) {
                        put(new Vector(1, i, 0), Material.SPRUCE_LEAVES);
                        put(new Vector(-1, i, 0), Material.SPRUCE_LEAVES);
                        put(new Vector(0, i, 1), Material.SPRUCE_LEAVES);
                        put(new Vector(0, i, -1), Material.SPRUCE_LEAVES);
                    }
                }
                put(new Vector(0, 6, 0), Material.SPRUCE_LEAVES);

                put(new Vector(0, 7, 0), Material.GLOWSTONE);// Star

                put(new Vector(1, 4, 0), Material.SPRUCE_LEAVES);
                put(new Vector(1, 4, 1), Material.SPRUCE_LEAVES);
                put(new Vector(1, 4, -1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 4, -1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 4, 1), Material.SPRUCE_LEAVES);

                put(new Vector(1, 2, 1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 2, -1), Material.SPRUCE_LEAVES);
                put(new Vector(1, 2, -1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 2, 1), Material.SPRUCE_LEAVES);

                put(new Vector(2, 2, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 2, 2), Material.SPRUCE_LEAVES);
                put(new Vector(-2, 2, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 2, -2), Material.SPRUCE_LEAVES);
            }
        }));

        TreeLevel.TREE = new TreeLevel("tree", Effects.AMBIENT_SNOW, Effects.TREE_GOLD_SWAG, null, TreeLevel.MAGIC_TREE, tree_delay, treeLevelUp, new StructureTemplate(new HashMap<Vector, Material>() {
            private static final long serialVersionUID = 1L;

            {
                put(new Vector(0, -1, 0), Material.GRASS_BLOCK);
                put(new Vector(0, 0, 0), Material.SPRUCE_LOG);
                put(new Vector(0, 1, 0), Material.SPRUCE_LOG);
                put(new Vector(0, 2, 0), Material.SPRUCE_LOG);
                put(new Vector(0, 3, 0), Material.SPRUCE_LOG);
                put(new Vector(0, 4, 0), Material.SPRUCE_LOG);
                put(new Vector(0, 5, 0), Material.SPRUCE_LEAVES);
                put(new Vector(1, 4, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 4, 1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 4, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 4, -1), Material.SPRUCE_LEAVES);

                put(new Vector(1, 1, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 1, 1), Material.SPRUCE_LEAVES);
                put(new Vector(1, 1, 1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 1, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 1, -1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 1, -1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 1, 1), Material.SPRUCE_LEAVES);
                put(new Vector(1, 1, -1), Material.SPRUCE_LEAVES);

                put(new Vector(1, 2, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 2, 1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 2, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 2, -1), Material.SPRUCE_LEAVES);

            }
        }));

        TreeLevel.SMALL_TREE = new TreeLevel("small_tree", Effects.AMBIENT_PORTAL, Effects.TREE_RED_SWAG, null, TreeLevel.TREE, small_delay, smallLevelUp, new StructureTemplate(new HashMap<Vector, Material>() {
            private static final long serialVersionUID = 1L;

            {
                put(new Vector(0, -1, 0), Material.GRASS_BLOCK);
                put(new Vector(0, 0, 0), Material.SPRUCE_LOG);
                put(new Vector(0, 1, 0), Material.SPRUCE_LOG);
                put(new Vector(0, 2, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 3, 0), Material.SPRUCE_LEAVES);

                put(new Vector(1, 1, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 1, 1), Material.SPRUCE_LEAVES);
                put(new Vector(1, 1, 1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 1, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 1, -1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 1, -1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 1, 1), Material.SPRUCE_LEAVES);
                put(new Vector(1, 1, -1), Material.SPRUCE_LEAVES);

                put(new Vector(1, 2, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 2, 1), Material.SPRUCE_LEAVES);
                put(new Vector(-1, 2, 0), Material.SPRUCE_LEAVES);
                put(new Vector(0, 2, -1), Material.SPRUCE_LEAVES);

            }
        }));

        TreeLevel.SAPLING = new TreeLevel("sapling", Effects.AMBIENT_SAPLING, null, null, TreeLevel.SMALL_TREE, sapling_delay, saplingLevelUp, new StructureTemplate(new HashMap<Vector, Material>() {
            private static final long serialVersionUID = 1L;

            {
                put(new Vector(0, -1, 0), Material.GRASS_BLOCK);
                put(new Vector(0, 0, 0), Material.SPRUCE_SAPLING);
            }
        }));
    }
}
