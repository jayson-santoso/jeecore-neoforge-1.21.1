package net.sonflowers.jeecore.gene.dryad;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.sonflowers.jeecore.JeeCore;

public final class DryadFruitParticles {
    public static final float AURA_SPAWN_SPEED = 0.70f;
    public static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, JeeCore.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> IMPACT_CLOUD =
            TYPES.register("dryad_fruit_impact_cloud", () -> new SimpleParticleType(false));

    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> AURA_POOF =
            TYPES.register("dryad_aura_poof", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> AURA_TOTEM =
            TYPES.register("dryad_aura_totem", () -> new SimpleParticleType(false));

    private DryadFruitParticles() {}
}
