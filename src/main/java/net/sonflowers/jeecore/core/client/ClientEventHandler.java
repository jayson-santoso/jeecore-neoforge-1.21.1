package net.sonflowers.jeecore.core.client;

import net.sonflowers.jeecore.gene.infernal.client.InfernalSmokeBarRenderer;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemOverheatBarRenderer;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemHeatOverlay;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemRepairHud;
import net.sonflowers.jeecore.gene.nimbus.client.DashOverlayRenderer;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.sonflowers.jeecore.JeeCore;

/**
 * Registers client key bindings, menu screens, and HUD layers on the mod event bus.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public class ClientEventHandler {
    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KeyBindings.PRIMARY_ABILITY);
        event.register(KeyBindings.SECONDARY_ABILITY);
        event.register(KeyBindings.ALTERNATIVE_ABILITY);
    }

    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        ResourceLocation terragolemHeat = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_heat");
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CAMERA_OVERLAYS,
                terragolemHeat, new TerragolemHeatOverlay());
        event.registerAbove(terragolemHeat,
                ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terra-armor-mask"),
                new net.sonflowers.jeecore.gene.terragolem.client.TerraArmorMaskOverlay());
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "windrunner"),
                new net.sonflowers.jeecore.gene.nimbus.client.WindrunnerHud());
        event.registerAboveAll(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "dash_overlay"), 
            new DashOverlayRenderer());
        event.registerAboveAll(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "ability_cooldowns"),
            new AbilityCooldownRenderer());
        event.registerAboveAll(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "infernal_smoke_bar"),
            new InfernalSmokeBarRenderer());
        event.registerAboveAll(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_overheat_bar"),
            new TerragolemOverheatBarRenderer());
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_repair"),
                new TerragolemRepairHud());
    }
}
