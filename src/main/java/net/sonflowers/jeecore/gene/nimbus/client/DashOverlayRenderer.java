package net.sonflowers.jeecore.gene.nimbus.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.sonflowers.jeecore.gene.infernal.server.SmokeManager;

/**
 * Renders the local dash overlay with a brief fade after the server ends the dash.
 */
public class DashOverlayRenderer implements LayeredDraw.Layer {
    private static final ResourceLocation NAUSEA_TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/nausea.png");
    private static ClientLevel dashLevel;
    private static LocalPlayer dashPlayer;
    private static double dashStarted;
    private static double fadeStarted = Double.NEGATIVE_INFINITY;

    public static void setActive(boolean value) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double now = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
        if (value) {
            dashLevel = mc.level;
            dashPlayer = mc.player;
            dashStarted = now;
            fadeStarted = Double.POSITIVE_INFINITY;
        } else if (dashLevel == mc.level && dashPlayer == mc.player && fadeStarted == Double.POSITIVE_INFINITY) {
            // Preserve a short pulse even if start and stop arrive in the same frame.
            fadeStarted = Math.max(now, dashStarted + 2);
        }
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != dashLevel || mc.player != dashPlayer) {
            dashLevel = null;
            dashPlayer = null;
            fadeStarted = Double.NEGATIVE_INFINITY;
        }
        if (mc.options.hideGui || mc.level == null || mc.player == null) return;
        boolean smokeForm = SmokeManager.isSmoking(mc.player.getUUID());
        double now = mc.level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(false);
        float dashOpacity = Mth.clamp(1 - (float) ((now - fadeStarted) / 3), 0, 1) * 0.07f;
        if (dashOpacity <= 0 && !smokeForm) return;

        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        if (smokeForm) {
            RenderSystem.setShaderColor(1.0f, 0.52f, 0.08f, 0.204f);
        } else {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, dashOpacity);
        }

        graphics.blit(NAUSEA_TEXTURE, 0, 0, 0, 0, width, height, width, height);

        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
