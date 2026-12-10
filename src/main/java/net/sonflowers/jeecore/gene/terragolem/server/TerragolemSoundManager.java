package net.sonflowers.jeecore.gene.terragolem.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.registry.ModSounds;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemImpactShakePayload;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Plays Terragolem sound cues and manages footstep cadence.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class TerragolemSoundManager {
    private static final Map<UUID, Stride> STRIDES = new HashMap<>();
    private static final Set<UUID> SPRINT_JUMPS = new HashSet<>();
    private static class Stride {
        Vec3 previous;
        double distance;
        int ticks;
        Stride(Vec3 position) { previous = position; }
    }

    public static void play(Player player, SoundEvent sound, float volume, float pitch) {
        if (player.level() instanceof ServerLevel level) playAt(level, player.position(), sound, volume, pitch);
    }

    public static void playAt(ServerLevel level, Vec3 pos, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, pos.x, pos.y, pos.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    public static void burst(Player player, float charge) {
        boolean heavy = charge >= 0.8f;
        SoundEvent blast = heavy ? ModSounds.TERRAGOLEM_PRIMARY_HEAVY_BLAST.get() : ModSounds.TERRAGOLEM_PRIMARY_BLAST.get();
        play(player, blast, 0.85f + charge * 0.55f, 1.0f);
        if (heavy) {
            play(player, ModSounds.TERRAGOLEM_PRIMARY_BLAST_ECHO.get(), 0.58f + (charge - 0.8f) * 1.2f,
                    1.0f - (charge - 0.8f) * 0.3f);
        }
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        UUID id = player.getUUID();
        if (!player.isAlive() || GeneHelper.getPlayerGene(player) != Gene.TERRAGOLEM
                || player.isPassenger() || player.isInWater()) {
            STRIDES.remove(id);
            SPRINT_JUMPS.remove(id);
            return;
        }
        if (!player.onGround()) {
            if (player.isSprinting() && player.getDeltaMovement().y > 0.1) SPRINT_JUMPS.add(id);
            STRIDES.remove(id);
            return;
        }
        boolean armored = TerraArmorManager.isAtFullSize(player);
        boolean landedFromSprintJump = SPRINT_JUMPS.remove(id);
        if (landedFromSprintJump) {
            playFootstep(player, armored);
            STRIDES.put(id, new Stride(player.position()));
            return;
        }
        if (!armored && !player.isSprinting()) {
            STRIDES.remove(id);
            return;
        }
        Stride stride = STRIDES.computeIfAbsent(id, ignored -> new Stride(player.position()));
        Vec3 movement = player.position().subtract(stride.previous);
        stride.previous = player.position();
        double travelled = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
        if (travelled > 2.0) { stride.distance = 0; return; }
        stride.distance += travelled;
        stride.ticks++;
        // Distance-driven cadence follows speed buffs without playing while stationary.
        double stepDistance = armored ? 1.7 : 1.85;
        if (stride.distance >= stepDistance && stride.ticks >= 4 && travelled > 0.01) {
            stride.distance %= stepDistance;
            stride.ticks = 0;
            playFootstep(player, armored);
        }
    }

    private static void playFootstep(ServerPlayer player, boolean armored) {
        float variation = player.getRandom().nextFloat() * 0.08f;
        if (armored) {
            play(player, SoundEvents.IRON_GOLEM_STEP, 1.15f, 0.52f + variation);
            play(player, SoundEvents.DEEPSLATE_STEP, 0.9f, 0.58f + variation);
            play(player, SoundEvents.NETHERITE_BLOCK_STEP, 0.6f, 0.48f + variation);
            sendArmorStepShake(player);
        } else {
            play(player, SoundEvents.IRON_GOLEM_STEP, 0.9f, 0.6f + variation);
            play(player, SoundEvents.DEEPSLATE_STEP, 0.7f, 0.65f + variation);
            play(player, SoundEvents.NETHERITE_BLOCK_STEP, 0.4f, 0.55f + variation);
        }
    }

    private static void sendArmorStepShake(ServerPlayer source) {
        double radius = 8.0;
        for (ServerPlayer recipient : source.serverLevel().getPlayers(player ->
                player.position().distanceToSqr(source.position()) <= radius * radius && !player.isSpectator())) {
            double distance = recipient.position().distanceTo(source.position());
            float strength = recipient == source ? 0.12f : (float) (0.075 * (1.0 - 0.45 * distance / radius));
            PacketDistributor.sendToPlayer(recipient, new TerragolemImpactShakePayload(strength));
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        STRIDES.remove(event.getEntity().getUUID());
        SPRINT_JUMPS.remove(event.getEntity().getUUID());
    }
}
