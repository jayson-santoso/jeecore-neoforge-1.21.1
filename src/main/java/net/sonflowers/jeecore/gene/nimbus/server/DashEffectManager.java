package net.sonflowers.jeecore.gene.nimbus.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.gene.nimbus.network.CloudPayload;
import net.sonflowers.jeecore.gene.nimbus.network.DashEffectPayload;
import net.sonflowers.jeecore.gene.nimbus.server.CloudManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Runs server dash protection and invisibility, then clears synchronized effects after landing or
 * interruption.
 */
public class DashEffectManager {
    private static final Map<UUID, Long> DASH_EFFECTS = new HashMap<>();
    private static final int MIN_DURATION_TICKS = 10; // Minimum 0.5 seconds before dash can end.

    public static void startDashEffect(Player player) {
        NimbusLandingManager.beginDash(player);
        DASH_EFFECTS.put(player.getUUID(), player.level().getGameTime());

        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 200, 0, false, false));

        if (player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, new DashEffectPayload(true));
        }
    }

    public static boolean hasDashEffect(UUID uuid) {
        return DASH_EFFECTS.containsKey(uuid);
    }

    public static boolean isDashing(UUID uuid) {
        return DASH_EFFECTS.containsKey(uuid);
    }

    public static void tick(Player player) {
        UUID uuid = player.getUUID();
        if (!DASH_EFFECTS.containsKey(uuid)) return;

        long startTime = DASH_EFFECTS.get(uuid);
        long current = player.level().getGameTime();
        long elapsed = current - startTime;

        // Only allow ending after minimum duration threshold.
        if (elapsed < MIN_DURATION_TICKS) return;

        // Check if should end (on ground, in water, or elytra flying).
        if (player.onGround() || player.isInWater() || player.isFallFlying()) {
            endDashEffect(player);
        }
    }

    private static void endDashEffect(Player player) {
        DASH_EFFECTS.remove(player.getUUID());

        NimbusLandingManager.dashEnded(player);

        player.removeEffect(MobEffects.INVISIBILITY);

        CloudManager.setClouded(player.getUUID(), false);
        if (player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayersTrackingEntity(sp, new CloudPayload(player.getUUID(), false));
            PacketDistributor.sendToPlayer(sp, new CloudPayload(player.getUUID(), false));
        }

        if (player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, new DashEffectPayload(false));
        }

    }
}
