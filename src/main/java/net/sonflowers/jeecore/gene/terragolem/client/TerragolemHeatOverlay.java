package net.sonflowers.jeecore.gene.terragolem.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneDataAttachment;
import net.sonflowers.jeecore.core.gene.GeneHelper;

/** Shows the local Terragolem's heat and sustained beam through a red nausea vignette. */
public final class TerragolemHeatOverlay implements LayeredDraw.Layer {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/nausea.png");
    private static final float WARNING_HEAT_RATIO = 0.75f;
    private static final float HELD_BEAM_OPACITY = 0.17f;
    private static final float PEAK_HEAT_OPACITY = 0.493f;
    private static final double PULSE_PERIOD_TICKS = 52;

    private ClientLevel level;
    private LocalPlayer player;
    private double lastGameTime;
    private float opacity;

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level || mc.player != player) {
            level = mc.level;
            player = mc.player;
            opacity = 0;
            lastGameTime = Double.NaN;
        }
        if (level == null || player == null || !player.isAlive() || player.isSpectator()
                || mc.getCameraEntity() != player || GeneHelper.getPlayerGene(player) != Gene.TERRAGOLEM) {
            opacity = 0;
            lastGameTime = Double.NaN;
            return;
        }

        var data = player.getData(GeneDataAttachment.PLAYER_GENE_DATA);
        int maxHeat = data.getMaxOverheatBar();
        float heatRatio = maxHeat > 0 ? data.getOverheatBar() / (float) maxHeat : 0;
        float warning = Mth.clamp((heatRatio - WARNING_HEAT_RATIO) / (1 - WARNING_HEAT_RATIO), 0, 1);
        float minimum = TerragolemReadyUpRenderer.isHeld(player.getUUID()) ? HELD_BEAM_OPACITY : 0;
        float target = Mth.lerp(warning, minimum, PEAK_HEAT_OPACITY);

        double gameTime = level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(true);
        double elapsed = Double.isNaN(lastGameTime) ? 0 : Math.max(0, gameTime - lastGameTime);
        lastGameTime = gameTime;
        opacity = Mth.lerp((float) (1 - Math.exp(-elapsed / 3)), opacity, target);
        float pulse = 0.88f + 0.12f * (float) Math.sin(gameTime * (2 * Math.PI / PULSE_PERIOD_TICKS));
        float alpha = opacity * pulse * mc.options.screenEffectScale().get().floatValue();
        if (alpha < 0.004f) return;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1f, 0.14f, 0.14f, alpha);
        try {
            graphics.blit(TEXTURE, 0, 0, graphics.guiWidth(), graphics.guiHeight(), 0f, 0f, 1, 1, 1, 1);
        } finally {
            graphics.setColor(1f, 1f, 1f, 1f);
            RenderSystem.disableBlend();
        }
    }
}
