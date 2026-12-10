package net.sonflowers.jeecore.gene.dryad.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

final class DryadFruitParticle extends TextureSheetParticle {
    private static final float INITIAL_OPACITY = 0.85f;

    private DryadFruitParticle(ClientLevel level, double x, double y, double z,
                               double dx, double dy, double dz, SpriteSet sprites) {
        super(level, x, y, z);
        xd = dx;
        yd = dy + 0.012;
        zd = dz;
        friction = 0.88f;
        hasPhysics = false;
        quadSize = 0.045f + random.nextFloat() * 0.018f;
        lifetime = 14 + random.nextInt(6);
        setAlpha(INITIAL_OPACITY);
        pickSprite(sprites);
    }

    static ParticleProvider<SimpleParticleType> cloudProvider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) ->
                new DryadFruitParticle(level, x, y, z, dx, dy, dz, sprites);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public float getQuadSize(float partialTick) {
        return quadSize * (1 + 1.5f * Mth.clamp((age + partialTick) / lifetime, 0, 1));
    }

    @Override
    public void tick() {
        super.tick();
        float fade = Mth.clamp((age - 4.0f) / (lifetime - 4), 0, 1);
        setAlpha(INITIAL_OPACITY * (1 - fade));
    }
}
