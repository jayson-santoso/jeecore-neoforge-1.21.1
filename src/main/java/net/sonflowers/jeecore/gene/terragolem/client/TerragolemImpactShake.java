package net.sonflowers.jeecore.gene.terragolem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.sonflowers.jeecore.JeeCore;

/**
 * Applies a brief landing rumble to camera angles, with game-time decay and world cleanup.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerragolemImpactShake {
    private static final int DURATION_TICKS = 12;
    private static ClientLevel level;
    private static double started;
    private static float strength;

    private TerragolemImpactShake() {}

    public static void trigger(float amount) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null || !Float.isFinite(amount) || amount <= 0) return;
        double now = minecraft.level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        float remaining = level == minecraft.level ? remainingStrength(now) : 0;
        level = minecraft.level;
        started = now;
        strength = Math.max(remaining, Mth.clamp(amount, 0, 0.7f));
    }

    @SubscribeEvent
    public static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (level == null) return;
        if (minecraft.level != level || minecraft.player == null) { clear(); return; }
        if (minecraft.isPaused()) return;
        double now = level.getGameTime() + event.getPartialTick();
        float remaining = remainingStrength(now);
        if (remaining <= 0) { clear(); return; }
        // Like Infernal's shake, this changes only the rendered camera, never player aim or motion.
        float power = remaining * remaining;
        float age = (float) Math.max(0, now - started);
        event.setPitch(event.getPitch() + Mth.sin(age * 1.4f) * power * 10);
        event.setYaw(event.getYaw() + Mth.sin(age * 1.8f + 1.2f) * power * 7);
        event.setRoll(event.getRoll() + Mth.sin(age * 1.1f + 0.5f) * power * 8);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == level) clear();
    }

    private static float remainingStrength(double now) {
        return strength * Mth.clamp(1 - (float) (now - started) / DURATION_TICKS, 0, 1);
    }

    private static void clear() {
        level = null;
        strength = 0;
    }
}
