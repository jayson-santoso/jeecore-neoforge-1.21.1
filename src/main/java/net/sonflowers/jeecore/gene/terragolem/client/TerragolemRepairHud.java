package net.sonflowers.jeecore.gene.terragolem.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.NauseaOverlay;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;

import static net.sonflowers.jeecore.gene.terragolem.network.TerragolemRepairHudPayload.*;

/** Displays the local player's repair timing and the result of the last attempt. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerragolemRepairHud implements LayeredDraw.Layer {
    // The reference's centered 16-pixel shape within its 32-pixel canvas.
    private static final String[] RING_SHAPE = {
            "     ######     ",
            "   ##oooooo##   ",
            "  #oooooooooo#  ",
            " #oooo####oooo# ",
            " #oo##....##oo# ",
            "#ooo#......#ooo#",
            "#oo#........#oo#",
            "#oo#........#oo#",
            "#oo#........#oo#",
            "#oo#........#oo#",
            "#ooo#......#ooo#",
            " #oo##....##oo# ",
            " #oooo####oooo# ",
            "  #oooooooooo#  ",
            "   ##oooooo##   ",
            "     ######     "
    };
    private static final int RADIUS = RING_SHAPE.length / 2;
    private static final double REJUVENATION_FOV_KICK = 3.0;
    private static final Component RELEASE_CUE = Component.translatable("hud.jeecore.terragolem.repair.release");
    private static final List<RingPixel> RING = makeRing();

    private record RingPixel(int x, int y, double turn, char layer) {}
    private static ClientLevel level;
    private static LocalPlayer player;
    private static int phase;
    private static int durationTicks;
    private static int pausedAt = -1;
    private static double startedAt;
    private static float resultFill;
    private static double rejuvenationAt = Double.NEGATIVE_INFINITY;
    private static int rejuvenationTicks;

    public static void setPhase(int nextPhase, int nextDurationTicks, int elapsedTicks, boolean paused) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        double now = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(true);
        if (mc.level == level && mc.player == player) {
            resultFill = progress(ageAt(now));
        } else {
            resultFill = 0.0f;
            rejuvenationAt = Double.NEGATIVE_INFINITY;
        }
        level = mc.level;
        player = mc.player;
        phase = nextPhase;
        durationTicks = Math.max(1, nextDurationTicks);
        startedAt = now - elapsedTicks;
        pausedAt = paused ? elapsedTicks : -1;
        if (nextPhase == SUCCESS && nextDurationTicks > 0) {
            rejuvenationAt = now;
            rejuvenationTicks = nextDurationTicks;
        }
    }

    private static boolean isLocalTerragolem(Minecraft mc) {
        return level != null && player != null && mc.level == level && mc.player == player
                && player.isAlive() && !player.isSpectator() && GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM;
    }

    private static float rejuvenationPulse(double now) {
        return NauseaOverlay.swell((float) (now - rejuvenationAt), rejuvenationTicks);
    }

    @SubscribeEvent
    public static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (!event.usedConfiguredFov() || !isLocalTerragolem(mc)) return;
        float pulse = rejuvenationPulse(level.getGameTime() + event.getPartialTick());
        if (pulse > 0) {
            event.setFOV(event.getFOV() + REJUVENATION_FOV_KICK * mc.options.fovEffectScale().get() * pulse);
        }
    }

    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!isLocalTerragolem(mc) || mc.options.hideGui) return;
        double now = level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(true);
        float glow = rejuvenationPulse(now);
        NauseaOverlay.renderVignette(graphics, 1.0f, 0.96f, 0.71f, glow * 0.22f);
        if (phase == HIDDEN) return;
        double age = ageAt(now);
        boolean result = phase == SUCCESS || phase == MISSED;
        if (result && age >= RESULT_TICKS) return;
        float opacity = result ? 1.0f - (float) age / RESULT_TICKS : pausedAt >= 0 ? 0.60f : 1.0f;
        int centerX = graphics.guiWidth() / 2;
        int centerY = graphics.guiHeight() - 83;
        int edge = switch (phase) {
            case RELEASE -> 0xFFF3C7;
            case SUCCESS -> 0xFFFFEA;
            case INTERRUPTED -> 0xF16455;
            default -> 0x9B7443;
        };
        int color = switch (phase) {
            case RELEASE -> 0xFFE7A5;
            case SUCCESS -> 0xFFF9DD;
            case INTERRUPTED -> 0xB6362B;
            default -> 0xB7884B;
        };

        float fill = progress(age);
        graphics.drawManaged(() -> {
            drawRing(graphics, centerX, centerY, fill, edge, color, opacity);
            if (phase == INTERRUPTED) drawCrack(graphics, centerX, centerY, opacity);
        });
        if (phase == RELEASE && pausedAt < 0 && age < durationTicks) {
            graphics.drawCenteredString(mc.font, RELEASE_CUE, centerX, centerY - RADIUS - 11, 0xFFFFF3C7);
        }
    }

    private static List<RingPixel> makeRing() {
        List<RingPixel> pixels = new ArrayList<>();
        for (int y = 0; y < RING_SHAPE.length; y++) {
            String row = RING_SHAPE[y];
            for (int x = 0; x < row.length(); x++) {
                char layer = row.charAt(x);
                if (layer == ' ') continue;
                double turn = Math.atan2(x + 0.5 - RADIUS, RADIUS - y - 0.5) / (2.0 * Math.PI);
                pixels.add(new RingPixel(x - RADIUS, y - RADIUS, turn < 0 ? turn + 1.0 : turn, layer));
            }
        }
        return pixels;
    }

    private static void drawRing(GuiGraphics graphics, int centerX, int centerY, float progress,
                                 int edge, int fill, float opacity) {
        int outline = tint(FastColor.ARGB32.lerp(0.35f, 0x211913, edge), opacity);
        int center = tint(0x211913, 0.58f * opacity);
        int filled = tint(fill, opacity);
        int empty = tint(0x382A22, opacity);
        for (RingPixel pixel : RING) {
            int color = switch (pixel.layer()) {
                case 'o' -> pixel.turn() < progress ? filled : empty;
                case '#' -> outline;
                default -> center;
            };
            int x = centerX + pixel.x();
            int y = centerY + pixel.y();
            graphics.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static void drawCrack(GuiGraphics graphics, int x, int y, float opacity) {
        int dark = tint(0x521B17, opacity);
        int red = tint(0xF16455, opacity);
        graphics.fill(x + 2, y - 8, x + 4, y - 5, dark);
        graphics.fill(x + 1, y - 6, x + 3, y - 3, dark);
        graphics.fill(x, y - 4, x + 2, y, red);
        graphics.fill(x - 3, y - 1, x + 1, y + 1, red);
        graphics.fill(x - 3, y + 1, x - 2, y + 4, red);
        graphics.fill(x - 4, y + 3, x - 2, y + 6, dark);
        graphics.fill(x - 5, y + 5, x - 3, y + 7, dark);
    }

    private static double ageAt(double now) {
        return pausedAt >= 0 ? pausedAt : Math.max(0.0, now - startedAt);
    }

    private static float progress(double age) {
        return switch (phase) {
            case CHARGING -> Mth.clamp((float) (age / durationTicks), 0.0f, 1.0f);
            case RELEASE, INTERRUPTED -> Mth.clamp(1.0f - (float) (age / durationTicks), 0.0f, 1.0f);
            case SUCCESS -> 1.0f;
            default -> resultFill;
        };
    }

    private static int tint(int rgb, float opacity) {
        return (Math.round(255 * opacity) << 24) | rgb;
    }
}
