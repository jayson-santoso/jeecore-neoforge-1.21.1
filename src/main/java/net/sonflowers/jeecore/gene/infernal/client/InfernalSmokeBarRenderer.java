package net.sonflowers.jeecore.gene.infernal.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.sonflowers.jeecore.core.client.ResourceBarSprite;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneDataAttachment;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.gene.PlayerGeneData;
import net.sonflowers.jeecore.gene.infernal.server.InfernalRageManager;

/**
 * Renders the local smoke resource HUD from synchronized Infernal ability state.
 */
public class InfernalSmokeBarRenderer implements LayeredDraw.Layer {
    private static final ResourceLocation BAR = ResourceBarSprite.texture("infernal_smoke_bar");

    private static float displayedResource = -1.0f;

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (GeneHelper.getPlayerGene(mc.player) != Gene.INFERNAL) return;

        PlayerGeneData data = mc.player.getData(GeneDataAttachment.PLAYER_GENE_DATA);
        int targetResource = data.getSmokeResource();
        int maxResource = data.getMaxSmokeResource();
        if (displayedResource < 0.0f) {
            displayedResource = targetResource;
        }

        float deltaTicks = Math.max(0.0f, deltaTracker.getGameTimeDeltaTicks());
        displayedResource = approach(displayedResource, targetResource, Math.max(1.0f, 18.0f * deltaTicks));

        float fillPercent = maxResource > 0 ? displayedResource / maxResource : 0.0f;
        fillPercent = Math.max(0.0f, Math.min(1.0f, fillPercent));

        // Smoke form is unavailable while raging or recovering, so the bar goes dark and stops smoking.
        boolean locked = InfernalRageManager.isRaging(mc.player) || data.getSmokeCooldownTicks() > 0;
        float brightness = locked ? 0.45f : 1;
        float greenBlue = !locked && targetResource < 12 ? 0.5f : brightness;
        double gameTime = mc.level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(true);
        ResourceBarSprite.draw(graphics, BAR, fillPercent, gameTime, !locked,
                brightness, greenBlue, greenBlue, 0, 0);
    }

    private static float approach(float current, float target, float maxStep) {
        if (current < target) return Math.min(target, current + maxStep);
        if (current > target) return Math.max(target, current - maxStep);
        return current;
    }
}
