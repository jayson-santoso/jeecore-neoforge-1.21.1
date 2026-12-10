package net.sonflowers.jeecore.core.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.network.UseAbilityPayload;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.nimbus.client.NimbusGustClient;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemReadyUpInputHandler;

/**
 * Connects client setup and player ticks to local ability input and HUD initialization.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public class ClientSetup {
    private static boolean infernalSecondaryHeld;
    private static boolean infernalAlternativeHeld;

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        NeoForge.EVENT_BUS.addListener(ClientSetup::onClientTick);
    }

    private static void onClientTick(PlayerTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.getEntity() != minecraft.player
                || !event.getEntity().level().isClientSide) return;
        // Reset HUD state on first tick after respawn/login (client-side detection).
        if (event.getEntity().tickCount == 1) {
            ClientHudState.reset();
        }

        Gene gene = GeneHelper.getPlayerGene(event.getEntity());
        if (gene != Gene.INFERNAL || event.getEntity().tickCount == 1) {
            infernalSecondaryHeld = false;
            infernalAlternativeHeld = false;
        }
        TerragolemReadyUpInputHandler.updateAbilityKeys(minecraft, gene == Gene.TERRAGOLEM);
        if (gene == Gene.TERRAGOLEM) {
            NimbusGustClient.updateInput(false);
            return;
        }
        if (gene != Gene.DRYAD && KeyBindings.PRIMARY_ABILITY.consumeClick()) {
            PacketDistributor.sendToServer(new UseAbilityPayload(UseAbilityPayload.PRIMARY));
        }
        boolean secondaryPressed = KeyBindings.SECONDARY_ABILITY.consumeClick();
        boolean nimbus = gene == Gene.NIMBUS;
        // Drain repeat events during a hold so none remain queued after key release.
        if (nimbus || gene == Gene.INFERNAL) {
            while (KeyBindings.SECONDARY_ABILITY.consumeClick()) secondaryPressed = true;
        }
        NimbusGustClient.updateInput(secondaryPressed && nimbus);
        boolean alternativePressed = false;
        while (KeyBindings.ALTERNATIVE_ABILITY.consumeClick()) alternativePressed = true;
        if (gene == Gene.INFERNAL) {
            if (minecraft.screen == null && minecraft.player.isAlive() && !minecraft.player.isSpectator()) {
                if (secondaryPressed && !infernalSecondaryHeld) {
                    PacketDistributor.sendToServer(new UseAbilityPayload(UseAbilityPayload.SECONDARY));
                }
                if (alternativePressed && !infernalAlternativeHeld) {
                    PacketDistributor.sendToServer(new UseAbilityPayload(UseAbilityPayload.ALTERNATIVE));
                }
            }
            infernalSecondaryHeld = KeyBindings.SECONDARY_ABILITY.isDown();
            infernalAlternativeHeld = KeyBindings.ALTERNATIVE_ABILITY.isDown();
        } else if (secondaryPressed && !nimbus) {
            PacketDistributor.sendToServer(new UseAbilityPayload(UseAbilityPayload.SECONDARY));
        }
    }
}
