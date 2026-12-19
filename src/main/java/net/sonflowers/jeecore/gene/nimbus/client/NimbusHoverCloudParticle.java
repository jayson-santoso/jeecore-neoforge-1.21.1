package net.sonflowers.jeecore.gene.nimbus.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.SoftCloudParticle;
import net.sonflowers.jeecore.gene.nimbus.NimbusParticles;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class NimbusHoverCloudParticle {
    private NimbusHoverCloudParticle() {}
    @SubscribeEvent public static void register(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(NimbusParticles.HOVER_CLOUD.get(),
                sprites -> SoftCloudParticle.provider(sprites, .94f, .97f, 1));
    }
}
