package com.lucidaps.xmas;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.particle.Particle;
import com.github.retrooper.packetevents.protocol.particle.data.ParticleDustData;
import com.github.retrooper.packetevents.protocol.particle.type.ParticleType;
import com.github.retrooper.packetevents.protocol.particle.type.ParticleTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerParticle;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;

public class ParticleContainer {
    static final int RANGE = 16;
    private static final List<ParticleDustData> COLORS = List.of(
            new ParticleDustData(1f, 0, 255, 0), new ParticleDustData(1f, 255, 0, 0),
            new ParticleDustData(1f, 0, 255, 255), new ParticleDustData(1f, 255, 255, 0),
            new ParticleDustData(1f, 0, 0, 255), new ParticleDustData(1f, 255, 0, 255));

    private final ParticleType<?> type;
    private final Vector3f offset;
    private final float speed;
    private final int count;

    ParticleContainer(ParticleType<?> type, float x, float y, float z, float speed, int count) {
        this.type = type;
        this.offset = new Vector3f(x, y, z);
        this.speed = speed;
        this.count = count;
    }

    public void playEffect(Location block) {
        playEffect(block, block.getNearbyPlayers(RANGE + 1));
    }

    void playEffect(Location block, Collection<Player> viewers) {
        Location center = block.clone().add(0.5, 0.5, 0.5);
        Vector3d position = new Vector3d(center.getX(), center.getY(), center.getZ());
        Particle<?> particle = type == ParticleTypes.DUST
                ? new Particle<>(ParticleTypes.DUST, COLORS.get(Main.RANDOM.nextInt(COLORS.size())))
                : new Particle<>(type);
        for (Player viewer : viewers) {
            if (viewer.getLocation().distanceSquared(center) < RANGE * RANGE) {
                var packet = new WrapperPlayServerParticle(particle, false, position, offset, speed, count);
                PacketEvents.getAPI().getPlayerManager().sendPacket(viewer, packet);
            }
        }
    }
}
