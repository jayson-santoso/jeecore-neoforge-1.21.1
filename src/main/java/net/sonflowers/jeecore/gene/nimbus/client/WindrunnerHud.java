package net.sonflowers.jeecore.gene.nimbus.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.NauseaOverlay;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneDataAttachment;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.nimbus.WindrunnerState;
import net.sonflowers.jeecore.gene.nimbus.WindrunnerHudArrows;

/**
 * Renders the local momentum HUD and transition feedback from owner-only synchronized Windrunner
 * state.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class WindrunnerHud implements LayeredDraw.Layer {
    private WindrunnerState owner;
    private float displayed;

    private static boolean visible(Minecraft mc) {
        return mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()
                && GeneHelper.getPlayerGene(mc.player) == Gene.NIMBUS;
    }

    private static float age(Minecraft mc, WindrunnerState s, double partial) {
        return (float)(mc.player.level().getGameTime() - s.transitionTick + partial);
    }

    private static float pulse(float age, float duration) {
        if (age < 0 || age >= duration) return 0;
        float t = age / duration;
        // Fast onset, eased return; deterministic at every frame rate.
        if (t < .22f) return t / .22f;
        float remaining = (1 - t) / .78f;
        return remaining * remaining;
    }

    @SubscribeEvent public static void fov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (!visible(mc) || !event.usedConfiguredFov()) return;
        var s = mc.player.getData(GeneDataAttachment.WINDRUNNER);
        if (s.promotionStage <= 0) return;
        double scale = mc.options.fovEffectScale().get();
        float promotionAge = (float)(mc.player.level().getGameTime() - s.promotionTick + event.getPartialTick());
        event.setFOV(event.getFOV() + (2 + 2 * s.promotionStage) * scale
                * NauseaOverlay.swell(promotionAge, 12 + 4 * s.promotionStage));
    }

    @Override public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!visible(mc)) { owner = null; displayed = 0; return; }
        var s = mc.player.getData(GeneDataAttachment.WINDRUNNER);
        if (owner != s) { owner = s; displayed = s.clientMomentum; }
        float partial = delta.getGameTimeDeltaPartialTick(true);
        float age = age(mc, s, partial);
        if (!mc.options.hideGui && s.promotionStage > 0) {
            float promotionAge = mc.player.level().getGameTime() - s.promotionTick + partial;
            float alpha = NauseaOverlay.swell(promotionAge, 6 + 2 * s.promotionStage)
                    * (.1275f + .0595f * s.promotionStage);
            NauseaOverlay.render(g, .96f, .99f, 1, alpha);
        }
        if (mc.options.hideGui) return;
        float interpolation = 1 - (float)Math.exp(-.35 * Math.max(0, delta.getGameTimeDeltaTicks()));
        if (s.transition < 0 && displayed > s.clientMomentum) displayed = s.clientMomentum;
        else displayed += (s.clientMomentum - displayed) * interpolation;
        int x = g.guiWidth() - 58 - WindrunnerHudArrows.WIDTH / 2;
        int y = g.guiHeight() - 78 - WindrunnerHudArrows.STACK_HEIGHT;
        float flash = pulse(age, 10);
        double ticks = mc.player.level().getGameTime() + partial;
        for (int i = 0; i < 3; i++) {
            int sy = y + WindrunnerHudArrows.top(i);
            float fill = WindrunnerHudArrows.fill(displayed, s.clientStage, i);
            boolean earned = i < s.clientStage;
            boolean changing = s.transition > 0 ? i == s.clientStage - 1 : i == s.clientStage;
            float promotionFlash = changing && s.transition > 0 ? flash : 0;
            float demotionFlash = changing && s.transition < 0 ? flash : 0;
            for (int py = -WindrunnerHudArrows.BORDER; py < WindrunnerHudArrows.HEIGHT + WindrunnerHudArrows.BORDER; py++) {
                for (int px = -WindrunnerHudArrows.BORDER; px < WindrunnerHudArrows.WIDTH + WindrunnerHudArrows.BORDER; px++) {
                    int color;
                    if (WindrunnerHudArrows.contains(px, py)) {
                        boolean filled = WindrunnerHudArrows.filled(px, py, fill);
                        color = 0x96203240;
                        if (filled) {
                            boolean bevel = !WindrunnerHudArrows.contains(px, py - 1);
                            color = s.clientDecaying ? (bevel ? 0xE4A5C9D4 : 0xD575A4B5)
                                    : (bevel ? 0xF2E1F9FF : 0xEAA3DFF2);
                            if (s.clientStage == 3) color = mix(color, 0xFFF8FDFF,
                                    WindrunnerHudArrows.wave(WindrunnerHudArrows.top(i) + py, ticks));
                        }
                        color = mix(color, 0xFFFFFFFF, promotionFlash);
                        color = mix(color, 0xBF7395A4, demotionFlash * .65f);
                    } else if (WindrunnerHudArrows.border(px, py)) {
                        boolean upperEdge = WindrunnerHudArrows.contains(px, py + 1);
                        color = earned ? (upperEdge ? 0xC785B5C7 : 0xCE203C4B)
                                : (upperEdge ? 0x76546E7D : 0x970C1B26);
                        color = mix(color, 0xF2FFFFFF, promotionFlash * .9f);
                    } else continue;
                    g.fill(x + px, sy + py, x + px + 1, sy + py + 1, color);
                }
            }
        }
    }

    private static int mix(int color, int target, float amount) {
        float t = Math.clamp(amount, 0, 1);
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int from = color >>> shift & 255, to = target >>> shift & 255;
            result |= Math.round(from + (to - from) * t) << shift;
        }
        return result;
    }
}
