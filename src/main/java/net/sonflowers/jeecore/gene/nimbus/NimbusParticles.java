package net.sonflowers.jeecore.gene.nimbus;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.sonflowers.jeecore.JeeCore;

public final class NimbusParticles {
    public static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, JeeCore.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> HOVER_CLOUD =
            TYPES.register("nimbus_hover_cloud", () -> new SimpleParticleType(false));
    private NimbusParticles() {}
}
