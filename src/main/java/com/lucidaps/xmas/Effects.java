package com.lucidaps.xmas;

import com.github.retrooper.packetevents.protocol.particle.type.ParticleTypes;

class Effects {

    public static final ParticleContainer AMBIENT_SAPLING = new ParticleContainer(ParticleTypes.PORTAL, 0.2f, 0.25f, 0.2f, 0.1f, 16);
    public static final ParticleContainer AMBIENT_PORTAL = new ParticleContainer(ParticleTypes.PORTAL, 2f, 2f, 2f, 0.1f, 16);
    public static final ParticleContainer TREE_SWAG = new ParticleContainer(ParticleTypes.DUST, 0.25f, 0.25f, 0.25f, 10f, 16);
    public static final ParticleContainer TREE_HEARTS_AMBIENT = new ParticleContainer(ParticleTypes.HEART, 1.25f, 1.25f, 1.25f, 10f, 1);
    public static final ParticleContainer TREE_RED_SWAG = new ParticleContainer(ParticleTypes.DUST, 0.25f, 0.25f, 0.25f, 0f, 16);
    public static final ParticleContainer TREE_WHITE_AMBIENT = new ParticleContainer(ParticleTypes.FIREWORK, 2.25f, 2.25f, 2.25f, 0f, 4);
    public static final ParticleContainer TREE_CRIT_SWAG = new ParticleContainer(ParticleTypes.CRIT, 0.25f, 0.25f, 0.25f, 0f, 16);
    public static final ParticleContainer TREE_GOLD_SWAG = new ParticleContainer(ParticleTypes.FLAME, 0.25f, 0.25f, 0.25f, 0f, 16);
    public static final ParticleContainer SMOKE = new ParticleContainer(ParticleTypes.LARGE_SMOKE, 0f, 0f, 0f, 0f, 16);

    public static final ParticleContainer GROW = new ParticleContainer(ParticleTypes.HAPPY_VILLAGER, 0.25f, 0.25f, 0.25f, 1f, 16);
    public static final ParticleContainer AMBIENT_SNOW = new ParticleContainer(ParticleTypes.ITEM_SNOWBALL, 1.5f, 3f, 1.5f, 0, 16);

}
