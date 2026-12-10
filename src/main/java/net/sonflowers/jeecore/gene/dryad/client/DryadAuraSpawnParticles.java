package net.sonflowers.jeecore.gene.dryad.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ExplodeParticle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TotemParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.sonflowers.jeecore.gene.dryad.DryadFruitParticles;

/** Vanilla burst sprites with a slower, Dryad-specific simulation and sprite lifetime. */
final class DryadAuraSpawnParticles {
    private static final float SPEED = DryadFruitParticles.AURA_SPAWN_SPEED;

    private DryadAuraSpawnParticles() {}

    static ParticleProvider<SimpleParticleType> poofProvider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new Poof(level, x, y, z, dx, dy, dz, sprites);
    }

    static ParticleProvider<SimpleParticleType> totemProvider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new Totem(level, x, y, z, dx, dy, dz, sprites);
    }

    private static final class Poof extends ExplodeParticle {
        private Poof(ClientLevel level, double x, double y, double z,
                     double dx, double dy, double dz, SpriteSet sprites) {
            super(level, x, y, z, dx, dy, dz, sprites);
            xd *= SPEED;
            yd *= SPEED;
            zd *= SPEED;
            gravity *= SPEED * SPEED;
            friction = (float) Math.pow(friction, SPEED);
            lifetime = (int) Math.ceil(lifetime / SPEED);
        }
    }

    private static final class Totem extends TotemParticle {
        private Totem(ClientLevel level, double x, double y, double z,
                      double dx, double dy, double dz, SpriteSet sprites) {
            super(level, x, y, z, dx, dy, dz, sprites);
            xd *= SPEED;
            yd *= SPEED;
            zd *= SPEED;
            gravity *= SPEED * SPEED;
            friction = (float) Math.pow(friction, SPEED);
            lifetime = (int) Math.ceil(lifetime / SPEED);
        }
    }
}
