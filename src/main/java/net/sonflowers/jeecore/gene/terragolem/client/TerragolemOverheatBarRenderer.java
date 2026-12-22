package net.sonflowers.jeecore.gene.terragolem.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.sonflowers.jeecore.core.client.ClientHudState;
import net.sonflowers.jeecore.core.client.ResourceBarSprite;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneDataAttachment;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.gene.PlayerGeneData;

/**
 * Renders the local heat HUD with smoothed draining and synchronized overheat warnings.
 */
public class TerragolemOverheatBarRenderer implements LayeredDraw.Layer {
    private static final ResourceLocation BAR = ResourceBarSprite.texture("terragolem_overheat_bar");
    private static final float LOW_HEAT_SHAKE_TICKS = 8;
    private static final float CONVERSION_FLIGHT_TICKS = 15;

    private static float displayedHeat = -1.0f;
    private static int previousTargetHeat = -1;
    private static boolean fastCooling;
    private static ClientLevel previousLevel;
    private static double lowHeatShakeStart = Double.NEGATIVE_INFINITY;

    public static void shakeForLowHeat() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        syncLevel(mc.level);
        lowHeatShakeStart = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(true);
    }

    private static void syncLevel(ClientLevel level) {
        if (previousLevel == level) return;
        previousLevel = level;
        displayedHeat = -1;
        previousTargetHeat = -1;
        fastCooling = false;
        lowHeatShakeStart = Double.NEGATIVE_INFINITY;
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        if (GeneHelper.getPlayerGene(mc.player) != Gene.TERRAGOLEM) return;

        PlayerGeneData data = mc.player.getData(GeneDataAttachment.PLAYER_GENE_DATA);
        int targetHeat = data.getOverheatBar();
        int maxHeat = data.getMaxOverheatBar();
        syncLevel(mc.level);
        if (previousTargetHeat >= 0 && previousTargetHeat - targetHeat >= maxHeat * 0.1f) {
            fastCooling = true;
        }
        previousTargetHeat = targetHeat;
        if (displayedHeat < 0.0f) {
            displayedHeat = targetHeat;
        }

        float deltaTicks = Math.max(0.0f, deltaTracker.getGameTimeDeltaTicks());
        // Fuel cooling responds promptly; passive heat loss retains its smooth drain.
        float step = targetHeat >= displayedHeat
                ? Math.max(1.0f, 18.0f * deltaTicks)
                : (fastCooling ? 32.0f : 1.5f) * deltaTicks;
        displayedHeat = approach(displayedHeat, targetHeat, step);
        if (displayedHeat <= targetHeat) fastCooling = false;

        double gameTime = mc.level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(true);
        float conversionAge = (float) ClientHudState.getTerraArmorConversionAge(gameTime);
        float convertedHeat = ClientHudState.getTerraArmorConvertedHeat();
        boolean converting = convertedHeat > 0
                && conversionAge < TerraArmorHeartsHud.CONVERSION_DRAIN_TICKS + CONVERSION_FLIGHT_TICKS;
        float visibleHeat = converting ? convertedHeat * TerraArmorHeartsHud.remainingConversion(conversionAge)
                : displayedHeat;
        float fillPercent = maxHeat > 0 ? visibleHeat / maxHeat : 0.0f;
        fillPercent = Math.max(0.0f, Math.min(1.0f, fillPercent));

        float actualHeatPercent = maxHeat > 0 ? targetHeat / (float) maxHeat : 0.0f;
        float warningHeat = converting ? fillPercent : actualHeatPercent;
        boolean overheated = data.isOverheatPrimaryLocked();
        float heatZone = Mth.clamp((warningHeat - 0.75f) / 0.25f, 0, 1);
        float amplitude = overheated ? 1.8f : 3.3f * heatZone;
        double phase = gameTime * (overheated ? 0.32 : 1.55);
        float shakeX = amplitude * (float) Math.sin(phase);
        float shakeY = amplitude * 0.38f * (float) Math.sin(phase * 1.29);
        double lowHeatAge = gameTime - lowHeatShakeStart;
        if (lowHeatAge >= 0 && lowHeatAge < LOW_HEAT_SHAKE_TICKS) {
            float decay = 1 - (float) (lowHeatAge / LOW_HEAT_SHAKE_TICKS);
            shakeX += 3.8f * decay * decay * (float) Math.sin(lowHeatAge * 2.6);
        }

        // Warn from 75%; after overheating, use a steady slow pulse throughout cooldown.
        float greenBlue = 1;
        if (warningHeat >= 0.75f || overheated) {
            greenBlue = 1 - 0.84f * warningFlash(gameTime, warningHeat, overheated);
        }
        ResourceBarSprite.draw(graphics, BAR, fillPercent, gameTime, true, 1, greenBlue, greenBlue, shakeX, shakeY);
        if (converting && maxHeat > 0 && mc.getCameraEntity() == mc.player
                && ClientHudState.getTerraArmorAbsorptionPoints() > 0) {
            drawConversion(graphics, conversionAge, convertedHeat / maxHeat);
        }
    }

    private static void drawConversion(GuiGraphics graphics, float age, float sourceFill) {
        float targetX = TerraArmorHeartsHud.targetX();
        float targetY = TerraArmorHeartsHud.targetY();
        if (targetX <= 0 || targetY <= 0) return;
        for (int index = 0; index < 18; index++) {
            float releaseTick = index * 0.75f;
            float travel = (age - releaseTick) / (CONVERSION_FLIGHT_TICKS - index % 3);
            if (travel < 0 || travel >= 1) continue;
            float eased = travel * (2 - travel);
            float arc = 4 * travel * (1 - travel);
            float originX = ResourceBarSprite.fillCenterX(graphics) + (index % 3 - 1);
            float originY = ResourceBarSprite.fillBottomY(graphics)
                    - ResourceBarSprite.FILL_HEIGHT * sourceFill * TerraArmorHeartsHud.remainingConversion(releaseTick);
            int pixelX = Math.round(Mth.lerp(eased, originX, targetX));
            int pixelY = Math.round(Mth.lerp(eased, originY, targetY) - arc * (13 + 3 * (index % 4)));
            int size = index % 3 == 0 ? 2 : 1;
            int color = index % 4 == 0 ? 0x00FFE6AB : overheatGradient((index % 6) / 5f) & 0xFFFFFF;
            int opacity = Math.round(255 * Math.min(1, (1 - travel) * 5));
            if (opacity >= 4) graphics.fill(pixelX, pixelY, pixelX + size, pixelY + size, (opacity << 24) | color);
        }
    }

    public static float warningFlash(double gameTime, float heatPercent, boolean overheated) {
        float heatZone = Math.max(0, Math.min(1, (heatPercent - 0.75f) / 0.25f));
        float speed = overheated ? 0.16f : 0.3f + 1.6f * heatZone;
        return (float) Math.sin(gameTime * speed) * 0.5f + 0.5f;
    }

    // Heat particle colors. t: 0 = light orange -> 1 = deep red pink.
    private static int overheatGradient(float t) {
        int r = (int) (255 + (215 - 255) * t);
        int g = (int) (180 + (25 - 180) * t);
        int b = (int) (90 + (95 - 90) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static float approach(float current, float target, float maxStep) {
        if (current < target) return Math.min(target, current + maxStep);
        if (current > target) return Math.max(target, current - maxStep);
        return current;
    }
}
