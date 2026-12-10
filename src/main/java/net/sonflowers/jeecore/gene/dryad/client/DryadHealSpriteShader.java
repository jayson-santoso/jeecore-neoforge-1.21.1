package net.sonflowers.jeecore.gene.dryad.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.sonflowers.jeecore.JeeCore;

import java.io.IOException;

/** Allows the healing sprites to fade to zero without the vanilla 0.1 alpha cutoff. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class DryadHealSpriteShader {
    private static ShaderInstance shader;

    private DryadHealSpriteShader() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "dryad_heal_sprite"),
                DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
    }

    public static ShaderInstance get() {
        return shader == null ? GameRenderer.getPositionTexColorShader() : shader;
    }
}
