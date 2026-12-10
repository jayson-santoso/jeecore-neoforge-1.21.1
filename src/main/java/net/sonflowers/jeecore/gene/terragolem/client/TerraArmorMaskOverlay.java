package net.sonflowers.jeecore.gene.terragolem.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.ClientHudState;
import net.sonflowers.jeecore.gene.terragolem.TerraArmorAnimation;

/**
 * Renders the first-person visor and times the viewport changes to the armor animation.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerraArmorMaskOverlay implements LayeredDraw.Layer {
    private static final ResourceLocation CRACKS = ResourceLocation.fromNamespaceAndPath(
            JeeCore.MOD_ID, "textures/gui/overlay/terragolem/visor_cracks.png");
    private static final float DROP_FOV_RESET_TICK = 4;
    private static final float STARTUP_BLACKOUT_END = 7;
    private static final float STARTUP_SCAN_TICKS = 8;
    private static final double VISOR_FOV_REDUCTION = 0.12;
    private static final int GRACE_TICKS = 100;
    private static final float HIT_EFFECT_TICKS = 6;

    private record Pixel(int x, int y, int id, float horizontal, float height, float depth, boolean boundary) {}
    private record AbsorbedHit(ClientLevel level, LocalPlayer player, double started) {}
    private static AbsorbedHit lastHit;
    private final List<Pixel> pixels = new ArrayList<>();
    private int width, height, pitch;

    public static void onAbsorbedHit() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!isLocalFirstPerson(minecraft)) return;
        double now = minecraft.level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        lastHit = new AbsorbedHit(minecraft.level, minecraft.player, now);
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        var minecraft = Minecraft.getInstance();
        if (!isLocalFirstPerson(minecraft)) return;
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        var state = TerraArmorTestLayer.localMaskOverlay(partialTick);
        int w = graphics.guiWidth(), h = graphics.guiHeight();
        if (w != width || h != height) rebuild(w, h);
        double gameTime = minecraft.level.getGameTime() + partialTick;
        float graceRemaining = ClientHudState.getTerraArmorGraceProgress(gameTime);
        if (lastHit != null && (lastHit.level != minecraft.level || lastHit.player != minecraft.player
                || gameTime - lastHit.started >= HIT_EFFECT_TICKS)) lastHit = null;
        float hitAge = lastHit == null ? HIT_EFFECT_TICKS : (float) Math.max(0, gameTime - lastHit.started);
        float hitFade = 1 - hitAge / HIT_EFFECT_TICKS;
        graphics.pose().pushPose();
        try {
            if (hitFade > 0) {
                float decay = hitFade * hitFade;
                graphics.pose().translate(2.7f * decay * Mth.cos(hitAge * 2.7f),
                        1.3f * decay * Mth.sin(hitAge * 3.1f), 0);
            }
            if (state != null) graphics.drawManaged(() -> draw(graphics, state));
            if (graceRemaining > 0) {
                drawCracks(graphics);
                graphics.drawManaged(() -> drawGraceInterference(graphics, gameTime, graceRemaining));
            }
            if (hitFade > 0) {
                graphics.drawManaged(() -> drawHitInterference(graphics, gameTime, hitAge, hitFade));
            }
        } finally {
            graphics.pose().popPose();
        }
        if (graceRemaining > 0) {
            float elapsed = (1 - graceRemaining) * GRACE_TICKS;
            float first = transitionDarkness(elapsed, 0, 0.6f, 0.9f, 2.4f);
            float second = transitionDarkness(elapsed, 3.5f, 4.1f, 4.4f, 5.9f);
            fill(graphics, 0, 0, width, height, Math.max(80 * first, 63 * second), 0xFFD3D0);
        }
        if (state != null) fill(graphics, 0, 0, width, height, 255 * visorBlackout(state), 0x000000);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!event.usedConfiguredFov() || !isLocalFirstPerson(minecraft)) return;
        var state = TerraArmorTestLayer.localMaskOverlay((float) event.getPartialTick());
        if (state == null || state.startupAge() < 0
                || (state.dropping() && state.dropAge() >= DROP_FOV_RESET_TICK)) return;
        double reduction = VISOR_FOV_REDUCTION * minecraft.options.fovEffectScale().get();
        event.setFOV(event.getFOV() * (1 - reduction));
    }

    private static boolean isLocalFirstPerson(Minecraft minecraft) {
        return minecraft.level != null && minecraft.player != null && minecraft.player.isAlive()
                && !minecraft.player.isSpectator() && minecraft.options.getCameraType().isFirstPerson()
                && minecraft.getCameraEntity() == minecraft.player;
    }

    private static float visorBlackout(TerraArmorTestLayer.MaskOverlayState state) {
        if (state.dropping()) {
            return transitionDarkness(state.dropAge(), 0, DROP_FOV_RESET_TICK, 5, 12);
        }
        return transitionDarkness(state.startupAge(), -5, 0, 1, STARTUP_BLACKOUT_END);
    }

    private static float transitionDarkness(float age, float start, float peak, float release, float end) {
        return TerraArmorAnimation.smooth((age - start) / (peak - start))
                * (1 - TerraArmorAnimation.smooth((age - release) / (end - release)));
    }

    private void drawCracks(GuiGraphics graphics) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1f, 1f, 1f, 0.221f);
        try {
            // Map the entire texture onto the viewport using UVs from zero to one.
            graphics.blit(CRACKS, 0, 0, width, height, 0f, 0f, 1, 1, 1, 1);
        } finally {
            graphics.setColor(1f, 1f, 1f, 1f);
            RenderSystem.disableBlend();
        }
    }

    private void drawGraceInterference(GuiGraphics graphics, double gameTime, float remaining) {
        float strength = Mth.clamp(remaining / 0.05f, 0, 1);
        int spacing = Math.max(4, height / 60);
        int offset = Math.floorMod((int) (gameTime * 0.65), spacing);
        int edge = width / 3;
        for (int y = offset; y < height; y += spacing) {
            fill(graphics, 0, y, edge, y + 1, 18 * strength, 0xE08A88);
            fill(graphics, width - edge, y, width, y + 1, 18 * strength, 0xE08A88);
        }

        // Short, uneven tracking bursts. Keep each pattern stable for two ticks.
        float elapsed = (1 - remaining) * GRACE_TICKS;
        int tick = (int) elapsed;
        int burstTick = tick % 15;
        if (burstTick >= 7) return;
        RandomSource noise = RandomSource.create(tick / 15 + Math.round(gameTime - elapsed));
        int bandTop = Math.round(height * (0.12f + 0.71f * noise.nextFloat()));
        int bandHeight = Math.max(5, height / 20);
        int bandY = bandTop + burstTick / 2;
        float disturbance = strength * (1 - burstTick / 7f);
        noise.setSeed(Math.floorDiv(tick, 2));
        drawTrackingBand(graphics, noise, bandY, bandHeight, edge, disturbance, 22);
    }

    private void drawHitInterference(GuiGraphics graphics, double gameTime, float age, float fade) {
        RandomSource noise = RandomSource.create(Math.round(gameTime - age));
        int bandY = Math.round(height * (0.20f + 0.55f * noise.nextFloat())) + (int) age;
        noise.setSeed(Math.round(gameTime - age) + (int) age / 2);
        drawTrackingBand(graphics, noise, bandY, Math.max(4, height / 24), width / 3, fade * 0.9f, 16);
    }

    private void drawTrackingBand(GuiGraphics graphics, RandomSource noise, int bandY, int bandHeight,
                                  int edge, float disturbance, int streaks) {
        fill(graphics, 0, bandY, edge, bandY + 2, 54 * disturbance, 0x15080B);
        fill(graphics, width - edge, bandY, width, bandY + 2, 54 * disturbance, 0x15080B);
        for (int i = 0; i < streaks; i++) {
            int y = bandY + noise.nextInt(bandHeight);
            int x = noise.nextInt(Math.max(1, edge));
            int length = Math.max(1, width / 80 + noise.nextInt(Math.max(1, width / 8)));
            int color = i % 3 == 0 ? 0x7B2736 : 0xE39B98;
            float opacity = (36 + noise.nextInt(45)) * disturbance;
            if (i % 2 == 0) {
                fill(graphics, x, y, Math.min(edge, x + length), y + 1, opacity, color);
            } else {
                fill(graphics, Math.max(width - edge, width - x - length), y, width - x, y + 1, opacity, color);
            }
        }
    }

    private void rebuild(int w, int h) {
        width = w; height = h; pitch = Math.max(4, h / 40);
        pixels.clear();
        int columns = Mth.ceil(w / (float) pitch), rows = Mth.ceil(h / (float) pitch);
        for (int row = 0; row < rows; row++) for (int column = 0; column < columns; column++) {
            float x = (column + .5f) * pitch / w * 2 - 1;
            float y = (row + .5f) * pitch / h * 2 - 1;
            float ax = Math.abs(x);
            // Stepped brow, tapered cheeks and a pointed jaw suggest the authored mask silhouette.
            float browLine = -.79f + .13f * Math.max(0, 1-ax/.58f);
            float cheekLine = .90f - .15f * TerraArmorAnimation.smooth((y+.1f)/1.1f);
            float jawLine = .88f - .17f * Math.max(0, 1-ax/.5f);
            boolean side = ax > cheekLine, brow = y < browLine, jaw = y > jawLine;
            if (!(side || brow || jaw)) continue;
            float distance = Float.POSITIVE_INFINITY;
            if (side) distance = Math.min(distance, ax-cheekLine);
            if (brow) distance = Math.min(distance, browLine-y);
            if (jaw) distance = Math.min(distance, y-jawLine);
            float edge = Mth.clamp(distance/.18f, 0, 1);
            pixels.add(new Pixel(column*pitch, row*pitch, row*columns+column, ax, (y+1)/2, edge,
                    distance < 2f*pitch/h));
        }
    }

    private void draw(GuiGraphics graphics, TerraArmorTestLayer.MaskOverlayState state) {
        float visorFade = state.dropping() ? 1 - TerraArmorAnimation.smooth((state.dropAge() - 1) / 3) : 1;
        if (visorFade <= 0) return;
        float boot = state.startupAge();
        float powered = boot < 0 ? 0 : TerraArmorAnimation.smooth(boot / 8);
        float tint = 0;
        if (boot >= 0) {
            if (boot < 1) tint = 30 * TerraArmorAnimation.smooth(boot);
            else if (boot < 3) tint = Mth.lerp(TerraArmorAnimation.smooth((boot-1)/2), 30, 12);
            else tint = Mth.lerp(TerraArmorAnimation.smooth((boot-3)/7), 12, 5);
        }
        fill(graphics, 0, 0, width, height, tint*visorFade, 0xB41420);
        if (powered > 0) {
            int spacing = Math.max(4, pitch);
            int offset = Math.floorMod((int) (boot*.4f), spacing);
            for (int y = offset; y < height; y += spacing)
                fill(graphics, 0, y, width, y+1, 26*powered*visorFade, 0xD83C48);
        }
        for (Pixel pixel : pixels) {
            float delay = TerraArmorAnimation.sectionDelay(4, state.seed(), pixel.id,
                    pixel.horizontal, pixel.height, pixel.depth > .7f);
            float age = state.formationAge() - delay;
            float reveal = TerraArmorAnimation.sectionReveal(age);
            if (reveal <= 0) continue;
            float bounce = TerraArmorAnimation.sectionBounce(age);
            float scale = (.25f + .75f*reveal) * (1+bounce*.4f);
            int size = Math.max(1, Math.round(pitch*scale));
            int x = pixel.x + (pitch-size)/2;
            int y = pixel.y + (pitch-size)/2 + Math.round((1-visorFade)*pitch*2);
            float alpha = (112 + pixel.depth*100) * TerraArmorAnimation.smooth(reveal*3) * visorFade;
            fill(graphics, x, y, Math.min(width, x+size), Math.min(height, y+size), alpha, 0x190F14);
            if (powered > 0 && pixel.boundary)
                fill(graphics, x, y, Math.min(width, x+size), y+1, 72*powered*visorFade, 0xE46B70);
        }
        float scanAge = boot - STARTUP_BLACKOUT_END;
        if (!state.dropping() && scanAge >= 0 && scanAge < STARTUP_SCAN_TICKS) {
            float opening = TerraArmorAnimation.smooth(scanAge / (STARTUP_SCAN_TICKS - 1));
            int extent = Math.round(opening*height*.5f);
            float alpha = (1 - scanAge / STARTUP_SCAN_TICKS) * 105;
            int top = height/2-extent, bottom = height/2+extent;
            fill(graphics, 0, top-6, width, top+8, alpha*.10f, 0xE75A62);
            fill(graphics, 0, top-2, width, top+4, alpha*.30f, 0xE75A62);
            fill(graphics, 0, top, width, top+2, alpha, 0xFF868C);
            if (extent > 1) {
                fill(graphics, 0, bottom-6, width, bottom+8, alpha*.10f, 0xE75A62);
                fill(graphics, 0, bottom-2, width, bottom+4, alpha*.30f, 0xE75A62);
                fill(graphics, 0, bottom, width, bottom+2, alpha, 0xFF868C);
            }
        }
    }

    private void fill(GuiGraphics graphics, int x0, int y0, int x1, int y1, float opacity, int rgb) {
        int alpha = Mth.clamp(Math.round(opacity * 0.85f), 0, 255);
        x0 = Mth.clamp(x0, 0, width); x1 = Mth.clamp(x1, 0, width);
        y0 = Mth.clamp(y0, 0, height); y1 = Mth.clamp(y1, 0, height);
        if (alpha > 0 && x1 > x0 && y1 > y0) graphics.fill(x0, y0, x1, y1, alpha<<24 | rgb);
    }
}
