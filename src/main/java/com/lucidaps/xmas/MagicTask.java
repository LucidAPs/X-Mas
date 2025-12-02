package com.lucidaps.xmas;

import org.bukkit.scheduler.BukkitRunnable;

class MagicTask extends BukkitRunnable {

    private final Main xmas;

    MagicTask(Main main) {
        this.xmas = main;
    }

    @Override
    public void run() {
        // If holiday auto-end reached, end once and then stop doing work
        if (Main.autoEnd && Main.endTime < System.currentTimeMillis()) {
            if (Main.inProgress) {
                xmas.end(); // sets inProgress = false & plugin-enabled = false in config
            }
            return; // don't cancel the task, just stop ticking trees
        }

        // Plugin manually disabled in config or via command
        if (!Main.inProgress) {
            return;
        }

        // Normal operation: tick all trees
        for (MagicTree tree : XMas.getAllTrees()) {
            tree.update();
        }
    }
}
