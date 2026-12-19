package net.sonflowers.jeecore.core.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** Translucent Nimbus cloud animation with randomized size and opacity. */
public final class SoftCloudParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final float peakOpacity;

    private SoftCloudParticle(ClientLevel level, double x, double y, double z,
                              double dx, double dy, double dz, SpriteSet sprites, float red, float green, float blue,
                              float tintVariation) {
        super(level, x, y, z);
        this.sprites = sprites;
        xd = dx;
        yd = dy;
        zd = dz;
        gravity = 0;
        friction = .92f;
        hasPhysics = false;
        quadSize = .16f + random.nextFloat() * .20f;
        peakOpacity = .24f + random.nextFloat() * .26f;
        lifetime = 36 + random.nextInt(13);
        float warmth = (random.nextFloat() * 2 - 1) * tintVariation;
        setColor(Mth.clamp(red + warmth, 0, 1), green, Mth.clamp(blue - warmth * .5f, 0, 1));
        setAlpha(0);
        setSpriteFromAge(sprites);
    }

    @Override public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override public float getQuadSize(float partialTick) {
        return quadSize * (1 + .35f * Mth.clamp((age + partialTick) / lifetime, 0, 1));
    }

    @Override public void tick() {
        super.tick();
        setSpriteFromAge(sprites);
        float appear = Mth.clamp(age / 3f, 0, 1);
        float fade = Mth.clamp((age - lifetime * .45f) / (lifetime * .55f), 0, 1);
        setAlpha(peakOpacity * appear * (1 - fade * fade * (3 - 2 * fade)));
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, float red, float green, float blue) {
        return provider(sprites, red, green, blue, 0);
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, float red, float green, float blue,
                                                                float tintVariation) {
        return (type, level, x, y, z, dx, dy, dz) ->
                new SoftCloudParticle(level, x, y, z, dx, dy, dz, sprites, red, green, blue, tintVariation);
    }

}
