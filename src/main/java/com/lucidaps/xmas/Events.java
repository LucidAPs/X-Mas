package com.lucidaps.xmas;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.Event;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import com.lucidaps.xmas.utils.TextUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

class Events implements Listener {
    static final NamespacedKey CRYSTAL = new NamespacedKey(Main.getInstance(), "crystal");
    private record Confirmation(UUID tree, long time) {}
    private final Map<UUID, Confirmation> destroyers = new HashMap<>();

    public void registerListener() {
        Bukkit.getPluginManager().registerEvents(this, Main.getInstance());
    }


    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreakPresent(BlockBreakEvent event) {
        if (XMas.processPresent(event.getBlock(), event.getPlayer())) event.setCancelled(true);
    }

    // Prevent bonemeal on magic tree
    @EventHandler
    public void onPlayerUseBonemeal(PlayerInteractEvent event) {
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK)
            if (MagicTree.isBlockBelongs(event.getClickedBlock()))
                if (event.getItem() != null)
                    if (event.getItem().getType() == Material.BONE_MEAL)
                        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerClickBlock(PlayerInteractEvent event) {
        if (event.getHand() == EquipmentSlot.OFF_HAND) return; //Event firing for both hands
        Player player = event.getPlayer();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            Block block = event.getClickedBlock();
            if (block == null || event.useInteractedBlock() == Event.Result.DENY) return;
            if (XMas.processPresent(block, player)) {
                event.setCancelled(true);
                return;
            }
            boolean mayUseItem = event.useItemInHand() != Event.Result.DENY;
            if (MagicTree.isBlockBelongs(block)) {
                event.setCancelled(true);
                MagicTree tree = MagicTree.getTreeByBlock(block);
                if (Main.inProgress) {
                    if (tree.getLevel().hasNext()) {
                        if (tree.canLevelUp()) {
                            if (!tree.tryLevelUp()) {
                                TextUtils.sendMessage(player, LocaleManager.GROW_NOT_ENOUGH_PLACE);
                            }
                        } else {
                            if (mayUseItem && event.getItem() != null) {
                                ItemStack is = event.getItem();
                                if (tree.grow(is.getType())) {
                                    if (player.getGameMode() != GameMode.CREATIVE) {
                                        if (is.getAmount() > 1) {
                                            is.setAmount(is.getAmount() - 1);
                                        } else {
                                            event.getPlayer().getInventory().setItemInMainHand(new ItemStack(Material.AIR));
                                        }
                                    }
                                }
                            }
                            if (tree.level.nextLevel != null) {
                                TextUtils.sendMessage(player, LocaleManager.GROW_LVL_PROGRESS);
                                for (String line : TextUtils.generateChatReqList(tree)) {
                                    TextUtils.sendMessage(player, line);
                                }

                                if (tree.getLevelupRequirements().size() == 0) {
                                    TextUtils.sendMessage(player, LocaleManager.GROW_LVL_READY);
                                }
                            }
                        }
                    } else {
                        TextUtils.sendMessage(player, LocaleManager.GROW_LEVEL_MAX);
                    }
                } else {
                    if (player.getUniqueId().equals(tree.getOwner())) {
                        tree.end();
                        TextUtils.sendMessage(player, LocaleManager.TIMEOUT);
                    } else {
                        TextUtils.sendMessage(player, LocaleManager.DESTROY_FAIL_OWNER);
                    }
                }
            } else if (mayUseItem && block.getType() == Material.SPRUCE_SAPLING && isCrystal(event.getItem())) {
                event.setCancelled(true);
                if (!Main.inProgress) {
                    TextUtils.sendMessage(player, LocaleManager.TIMEOUT);
                } else if (XMas.getTreesPlayerOwn(player).size() >= Main.MAX_TREE_COUNT) {
                    TextUtils.sendMessage(player, LocaleManager.TREE_LIMIT);
                } else if (!XMas.createMagicTree(player, block.getLocation())) {
                    TextUtils.sendMessage(player, LocaleManager.GROW_NOT_ENOUGH_PLACE);
                } else if (player.getGameMode() != GameMode.CREATIVE) {
                    event.getItem().subtract();
                }
            }
        }
    }

    private boolean isCrystal(ItemStack item) {
        if (item == null || item.getType() != Material.EMERALD) return false;
        if (Boolean.TRUE.equals(item.getPersistentDataContainer().get(CRYSTAL, PersistentDataType.BOOLEAN))) return true;
        // Recognize crystals issued before the ownership marker was added.
        ItemMeta meta = item.getItemMeta();
        return meta.hasLore() && meta.hasDisplayName() && meta.getDisplayName().equals(LocaleManager.CRYSTAL_NAME)
                && LocaleManager.CRYSTAL_LORE.equals(meta.getLore());
    }

    @EventHandler
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) {
            if (MagicTree.isBlockBelongs(block)) {
                event.setCancelled(true);
                break;
            }
        }
    }

    @EventHandler
    public void onBlockBreakByExplosion(EntityExplodeEvent event) {
        event.blockList().removeIf(MagicTree::isBlockBelongs);
    }

    @EventHandler
    public void onBlockExplosion(BlockExplodeEvent event) {
        event.blockList().removeIf(MagicTree::isBlockBelongs);
    }

    @EventHandler
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(MagicTree::isBlockBelongs)) event.setCancelled(true);
    }

    @EventHandler
    public void onBlockBurn(BlockBurnEvent event) {
        if (MagicTree.isBlockBelongs(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockSpread(BlockSpreadEvent event) {
        if (MagicTree.isBlockBelongs(event.getBlock())) {
            event.setCancelled(true);
        }
        for (BlockFace face : BlockFace.values()) {
            if (MagicTree.isBlockBelongs(event.getBlock().getRelative(face))) {
                event.setCancelled(true);
                break;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerBreakBlock(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (MagicTree.isBlockBelongs(block)) {
            event.setCancelled(true);
            MagicTree tree = MagicTree.getTreeByBlock(block);
            switch (block.getType()) {
                case SPRUCE_LOG:
                case SPRUCE_SAPLING:
                    if (!player.getUniqueId().equals(tree.getOwner()) && !player.hasPermission("xmas.admin")) {
                        TextUtils.sendMessage(player, LocaleManager.DESTROY_FAIL_OWNER);
                    } else if (!Main.inProgress) {
                        tree.end();
                    } else {
                        long now = System.currentTimeMillis();
                        var previous = destroyers.put(player.getUniqueId(), new Confirmation(tree.getTreeUID(), now));
                        if (previous != null && previous.tree().equals(tree.getTreeUID()) && now - previous.time() <= 10000) {
                            destroyers.remove(player.getUniqueId());
                            XMas.removeTree(tree);
                            TextUtils.sendMessage(player, LocaleManager.MONSTER);
                        } else {
                            String warning = block.getType() == Material.SPRUCE_LOG
                                    ? LocaleManager.DESTROY_WARNING : LocaleManager.DESTROY_SAPLING;
                            TextUtils.sendMessage(player, warning);
                            TextUtils.sendMessage(player, LocaleManager.DESTROY_TUT);
                        }
                    }
                    break;
                case SPRUCE_LEAVES:
                case GLOWSTONE:
                    if (Main.inProgress)
                        TextUtils.sendMessage(player, ChatColor.DARK_GREEN + LocaleManager.DESTROY_LEAVES_SANTA);
                    if (player.getUniqueId().equals(tree.getOwner()) || player.hasPermission("xmas.admin")) {
                        TextUtils.sendMessage(player, ChatColor.RED + LocaleManager.DESTROY_LEAVES_TUT);
                    } else {
                        TextUtils.sendMessage(player, LocaleManager.DESTROY_FAIL_OWNER);
                    }
                    break;
                default:
                    break;
            }
        }
    }

    @EventHandler
    public void onSaplingGrow(StructureGrowEvent event) {
        // Prevent magic tree to grow as normal
        if (event.getSpecies() == TreeType.REDWOOD) {
            if (MagicTree.isBlockBelongs(event.getLocation().getBlock())) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler
    public void disableDecay(LeavesDecayEvent e)
    {
        if(e.isCancelled())
            return;

        if(e.getBlock().getType() != Material.SPRUCE_LEAVES)
            return;

        if (MagicTree.isBlockBelongs(e.getBlock().getLocation().getBlock()))
            e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    private void disableFireworkDamage(EntityDamageByEntityEvent e)
    {
        if (e.getDamager().getType() == EntityType.FIREWORK_ROCKET) {
            if (e.getDamager().hasMetadata("nodamage")) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    private void chunkLoad(ChunkLoadEvent e)
    {
        XMas.chunkLoaded(e.getChunk());
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        destroyers.remove(event.getPlayer().getUniqueId());
    }
}
