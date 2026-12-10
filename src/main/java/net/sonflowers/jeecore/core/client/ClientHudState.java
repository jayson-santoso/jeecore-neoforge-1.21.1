package net.sonflowers.jeecore.core.client;

import net.minecraft.client.Minecraft;
import net.sonflowers.jeecore.core.network.CooldownStatePayload;

/**
 * Stores the local HUD cooldown mirror; reset clears initialization and transient display state.
 */
public class ClientHudState {
    private static CooldownState primaryCooldown = CooldownState.ready();
    private static CooldownState secondaryCooldown = CooldownState.ready();
    private static CooldownState alternativeCooldown = CooldownState.ready();
    private static boolean initialized = false;
    private static int pounceCharges;
    private static int terraArmorPhase;
    private static int terraArmorGraceTicks;
    private static double terraArmorPhaseStarted;
    private static float terraArmorAbsorption;
    private static float terraArmorConvertedHeat;
    private static int terraArmorGrantedPoints;
    private static double terraArmorConversionStarted;

    /** Estimates when a server HUD snapshot was sent, in the local render clock. */
    public static double snapshotGameTime(Minecraft minecraft) {
        double now = minecraft.level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        var connection = minecraft.getConnection();
        var info = connection == null || minecraft.player == null
                ? null : connection.getPlayerInfo(minecraft.player.getUUID());
        // Player-list latency is a smoothed round trip in milliseconds. One tick is 50 ms.
        double transitTicks = info == null || minecraft.hasSingleplayerServer()
                ? 0 : Math.max(0, info.getLatency()) / 100.0;
        return now - transitTicks;
    }

    public static void setTerraArmor(int phase, int graceTicks, double gameTime) {
        terraArmorPhase = Math.max(0, Math.min(2, phase));
        terraArmorGraceTicks = Math.max(0, graceTicks);
        terraArmorPhaseStarted = gameTime;
    }

    public static int getTerraArmorPhase() { return terraArmorPhase; }

    public static void setTerraArmorAbsorption(float absorption, float convertedHeat, double gameTime) {
        terraArmorAbsorption = Math.max(0, absorption);
        if (convertedHeat > 0 || terraArmorPhase == 0) {
            terraArmorConvertedHeat = Math.max(0, convertedHeat);
            terraArmorGrantedPoints = getTerraArmorAbsorptionPoints();
            terraArmorConversionStarted = gameTime;
        }
    }

    public static int getTerraArmorAbsorptionPoints() { return (int) Math.ceil(terraArmorAbsorption); }
    public static float getTerraArmorConvertedHeat() { return terraArmorConvertedHeat; }
    public static int getTerraArmorGrantedPoints() { return terraArmorGrantedPoints; }
    public static double getTerraArmorConversionAge(double gameTime) { return gameTime - terraArmorConversionStarted; }

    public static float getTerraArmorGraceProgress(double gameTime) {
        if (terraArmorPhase != 2 || terraArmorGraceTicks <= 0) return 0;
        return Math.max(0, Math.min(1, 1 - (float) (gameTime - terraArmorPhaseStarted) / terraArmorGraceTicks));
    }

    public static int getPounceCharges() {
        return pounceCharges;
    }

    public static void setPounceCharges(int charges) {
        pounceCharges = Math.max(0, Math.min(3, charges));
    }

    public static void setCooldown(int slot, int remainingTicks, int maxTicks, double gameTime) {
        CooldownState state = new CooldownState(Math.max(0, remainingTicks), Math.max(0, maxTicks), gameTime);
        switch (slot) {
            case CooldownStatePayload.PRIMARY -> primaryCooldown = state;
            case CooldownStatePayload.SECONDARY -> secondaryCooldown = state;
            case CooldownStatePayload.ALTERNATIVE -> alternativeCooldown = state;
            default -> { return; }
        }
        initialized = true;
    }

    public static CooldownState getPrimaryCooldown() {
        return primaryCooldown;
    }

    public static CooldownState getSecondaryCooldown() {
        return secondaryCooldown;
    }

    public static CooldownState getAlternativeCooldown() { return alternativeCooldown; }

    public static boolean isInitialized() {
        return initialized;
    }

    public static void reset() {
        primaryCooldown = CooldownState.ready();
        secondaryCooldown = CooldownState.ready();
        alternativeCooldown = CooldownState.ready();
        initialized = false;
        pounceCharges = 0;
        terraArmorPhase = 0;
        terraArmorGraceTicks = 0;
        terraArmorPhaseStarted = 0;
        terraArmorAbsorption = 0;
        terraArmorConvertedHeat = 0;
        terraArmorGrantedPoints = 0;
        terraArmorConversionStarted = 0;
    }

    public record CooldownState(int startingRemainingTicks, int maxTicks, double startGameTime) {
        public static CooldownState ready() {
            return new CooldownState(0, 0, 0.0);
        }

        public float remainingTicks(double gameTime) {
            return Math.max(0.0f, (float) (startingRemainingTicks - Math.max(0, gameTime - startGameTime)));
        }

        public float progress(double gameTime) {
            if (maxTicks <= 0) return 1.0f;
            return Math.max(0.0f, 1.0f - remainingTicks(gameTime) / maxTicks);
        }

        public boolean ready(double gameTime) {
            return remainingTicks(gameTime) <= 0.0f;
        }
    }
}
