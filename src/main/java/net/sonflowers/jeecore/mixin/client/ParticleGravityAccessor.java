package net.sonflowers.jeecore.mixin.client;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Particle.class)
public interface ParticleGravityAccessor {
    @Accessor("gravity")
    void jeecore$setGravity(float gravity);
}
