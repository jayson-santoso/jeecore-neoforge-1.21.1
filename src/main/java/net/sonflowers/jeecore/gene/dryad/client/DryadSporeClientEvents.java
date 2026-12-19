package net.sonflowers.jeecore.gene.dryad.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.registry.ModEntities;
import net.sonflowers.jeecore.gene.dryad.DryadFruitParticles;

/**
 * Registers Dryad entity renderers and model layers on the client mod event bus.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class DryadSporeClientEvents {
    private DryadSporeClientEvents() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.DRYAD_SPORE.get(), DryadSporeRenderer::new);
        event.registerEntityRenderer(ModEntities.DRYAD_FRUIT_CUBE.get(), DryadFruitCubeRenderer::new);
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(DryadSporeModel.LAYER, DryadSporeModel::createLayer);
        event.registerLayerDefinition(DryadFruitCubeRenderer.LAYER, DryadFruitCubeRenderer::createLayer);
    }

    @SubscribeEvent
    public static void registerParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(DryadFruitParticles.IMPACT_CLOUD.get(), DryadFruitParticle::cloudProvider);
        event.registerSpriteSet(DryadFruitParticles.AURA_POOF.get(), DryadAuraSpawnParticles::poofProvider);
        event.registerSpriteSet(DryadFruitParticles.AURA_TOTEM.get(), DryadAuraSpawnParticles::totemProvider);
    }

}
