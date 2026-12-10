package net.sonflowers.jeecore.gene.nimbus.client;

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

/** Preserves sprite-sheet colors and the low-alpha halo without discarding faint pixels. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class NimbusGustRingShader {
    private static ShaderInstance shader;
    private NimbusGustRingShader() {}
    @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "nimbus_gust_ring"),
                DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
    }
    public static ShaderInstance get() {
        return shader == null ? GameRenderer.getPositionTexColorShader() : shader;
    }
}
