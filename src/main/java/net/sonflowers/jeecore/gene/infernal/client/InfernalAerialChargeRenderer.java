package net.sonflowers.jeecore.gene.infernal.client;

import net.minecraft.client.Minecraft;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maintains client pounce state and camera feedback from server state.
 */
public class InfernalAerialChargeRenderer {
    private static final Set<UUID> POUNCING_PLAYERS = ConcurrentHashMap.newKeySet();
    private static float fovOffset;
    private static float impactFrameFlash;
    private static float heavyImpactShakeSteps;

    public static void setPouncing(UUID playerUUID, boolean active) {
        if (active) {
            POUNCING_PLAYERS.add(playerUUID);
        } else {
            POUNCING_PLAYERS.remove(playerUUID);
        }
    }

    public static boolean isPouncing(UUID playerUUID) {
        return POUNCING_PLAYERS.contains(playerUUID);
    }

    public static boolean isActive() {
        return !POUNCING_PLAYERS.isEmpty();
    }

    public static float getFovMultiplier(float steps) {
        Minecraft mc = Minecraft.getInstance();
        boolean localPouncing = mc.player != null && isPouncing(mc.player.getUUID());
        float target = localPouncing ? -0.08f : 0.0f;
        float speed = localPouncing ? 0.12f : 0.2f;
        fovOffset += (target - fovOffset) * (1 - (float) Math.pow(1 - speed, steps));
        if (!localPouncing && Math.abs(fovOffset) < 0.001f) {
            fovOffset = 0.0f;
        }
        return 1.0f + fovOffset;
    }

    public static void triggerImpactFrame(float intensity) {
        impactFrameFlash = Math.max(impactFrameFlash, intensity);
        heavyImpactShakeSteps = Math.max(heavyImpactShakeSteps, 14.0f * intensity);
    }

    public static float getImpactFrameFlash() {
        return impactFrameFlash;
    }

    public static void decayImpactFrameFlash(float steps) {
        impactFrameFlash *= (float) Math.pow(0.62f, steps);
        if (impactFrameFlash < 0.01f) {
            impactFrameFlash = 0.0f;
        }
    }

    public static float consumeHeavyShakeDecay(float steps) {
        float heavySteps = Math.min(steps, heavyImpactShakeSteps);
        heavyImpactShakeSteps -= heavySteps;
        return heavySteps;
    }
}
