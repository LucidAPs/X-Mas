package com.lucidaps.xmas;

import org.bukkit.scheduler.BukkitRunnable;

class PlayParticlesTask extends BukkitRunnable {
    @Override
    public void run() {
        if (Main.inProgress) XMas.getAllTrees().forEach(MagicTree::playParticles);
    }
}
