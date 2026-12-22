package net.sonflowers.jeecore.gene.terragolem.server;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.sonflowers.jeecore.core.registry.ModSounds;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemResetPayload;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.ability.AbilityHandler;
import net.sonflowers.jeecore.core.server.BeamManager;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemBeamBurstPayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemBigStunPayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemFlareHoldPayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemReadyUpStatePayload;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns server charge windows, burst and held-beam releases, stun lifetimes, and synchronized
 * ready-up visuals.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public class TerragolemReadyUpManager {
    // Charge timing and movement limits.
    public static final int CHARGE_TICKS = 60; // 3 seconds of charging up.
    public static final int WARNING_TICKS = 40; // 2 seconds of blinking warning.
    public static final int READY_UP_DURATION_TICKS = CHARGE_TICKS + WARNING_TICKS;
    public static final int BIG_STUN_TICKS = 100; // 5 second stun after the ready-up times out.
    public static final double CHARGE_HORIZONTAL_LIMIT = 0.02;
    private static final int SEGMENTS = 6; 
    private static final int BLINK_INTERVAL = 4; // Ticks per warning blink toggle.

    private static final ResourceLocation READY_UP_SLOWDOWN_ID = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_ready_up_slowdown");
    private static final ResourceLocation READY_UP_NO_JUMP_ID = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_ready_up_no_jump");

    // Player UUID to level game time at which the ready-up state started.
    private static final Map<UUID, Long> READY_UP_PLAYERS = new ConcurrentHashMap<>();
    // The sustained beam uses the former 30-block visual preset.
    private static final float HELD_FLARE_CHARGE = 4f / 6f;
    // Player UUID to held flare strength.
    private static final Map<UUID, Boolean> HELD_PLAYERS = new ConcurrentHashMap<>();
    // Player UUID to game time at which the post-release stun ends.
    private static final Map<UUID, Long> AFTERMATH_PLAYERS = new ConcurrentHashMap<>();
    // Player UUID to game time at which the bigger timeout stun ends.
    private static final Map<UUID, Long> BIG_STUN_PLAYERS = new ConcurrentHashMap<>();
    // Player UUID to last ready-up action-bar visual state sent to the client.
    private static final Map<UUID, Integer> ACTION_BAR_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, JumpFlight> PLAYER_JUMPS = new ConcurrentHashMap<>();

    private static final class JumpFlight {
        final int entityId;
        final ResourceKey<Level> dimension;
        final long started;
        boolean leftGround;
        JumpFlight(ServerPlayer player) {
            entityId = player.getId();
            dimension = player.level().dimension();
            started = player.level().getGameTime();
        }
    }

    // Charge lifecycle.
    public static void activate(Player player) {
        if (!canStartBeam(player) || !AbilityHandler.canUsePrimary(player)) return;

        TerragolemRepairManager.interrupt(player);
        READY_UP_PLAYERS.put(player.getUUID(), player.level().getGameTime());
        applyChargeAttributes(player);
        sync(player, true);
        TerragolemSoundManager.play(player, ModSounds.TERRAGOLEM_PRIMARY_IGNITE.get(), 0.85f, 1.0f);
    }

    public static void tick(Player player) {
        if (player.level().isClientSide) return;
        if (!player.isAlive()) {
            if (hasTransientState(player)) cancel(player);
            return;
        }
        TerragolemAbilityFuelManager.tickHeldBeam(player);
        long now = player.level().getGameTime();

        Long aftermathExpiry = AFTERMATH_PLAYERS.get(player.getUUID());
        if (aftermathExpiry != null && now >= aftermathExpiry) {
            AFTERMATH_PLAYERS.remove(player.getUUID());
            // Don't strip the attributes if a big stun is still active.
            if (!BIG_STUN_PLAYERS.containsKey(player.getUUID())) {
                removeReadyUpAttributes(player);
            }
        }
        Long bigStunExpiry = BIG_STUN_PLAYERS.get(player.getUUID());
        if (bigStunExpiry != null && now >= bigStunExpiry) {
            BIG_STUN_PLAYERS.remove(player.getUUID());
            // Don't strip the attributes if an aftermath stun is still active.
            if (!AFTERMATH_PLAYERS.containsKey(player.getUUID())) {
                removeReadyUpAttributes(player);
            }
        }

        Long start = READY_UP_PLAYERS.get(player.getUUID());
        if (start == null) return;
        restrainChargeMovement(player);

        long elapsed = now - start;
        if (elapsed > 0 && elapsed < CHARGE_TICKS && elapsed % 10 == 0) {
            float charge = elapsed / (float) CHARGE_TICKS;
            TerragolemSoundManager.play(player, ModSounds.TERRAGOLEM_PRIMARY_CHARGE.get(),
                    0.45f + charge * 0.3f, 0.76f + charge * 0.55f);
        }
        if (elapsed >= CHARGE_TICKS && elapsed < READY_UP_DURATION_TICKS && elapsed % 8 == 0) {
            float warning = (elapsed - CHARGE_TICKS) / (float) WARNING_TICKS;
            TerragolemSoundManager.play(player, ModSounds.TERRAGOLEM_PRIMARY_CRITICAL.get(),
                    0.74f + warning * 0.18f, 0.94f + warning * 0.32f);
        }
        if (elapsed >= READY_UP_DURATION_TICKS) {
            // No follow-up input received within the window; ready-up ends with the big stun.
            timeout(player);
            return;
        }
        sendActionBar(player, elapsed);
    }

    public static void cancel(Player player) {
        if (player.level().isClientSide) return;
        boolean hadState = hasTransientState(player);
        boolean held = HELD_PLAYERS.remove(player.getUUID()) != null;
        boolean charged = READY_UP_PLAYERS.remove(player.getUUID()) != null;
        AFTERMATH_PLAYERS.remove(player.getUUID());
        BIG_STUN_PLAYERS.remove(player.getUUID());
        ACTION_BAR_STATES.remove(player.getUUID());
        PLAYER_JUMPS.remove(player.getUUID());
        if (charged) AbilityHandler.setPrimaryCooldown(player);
        if (held) {
            BeamManager.setBeaming(player, false);
            AbilityHandler.setSecondaryCooldown(player);
        }
        removeReadyUpAttributes(player);
        if (hadState) clearActionBar(player);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new TerragolemResetPayload(player.getUUID()));
    }

    private static boolean hasTransientState(Player player) {
        UUID id = player.getUUID();
        return READY_UP_PLAYERS.containsKey(id) || HELD_PLAYERS.containsKey(id)
                || AFTERMATH_PLAYERS.containsKey(id) || BIG_STUN_PLAYERS.containsKey(id)
                || ACTION_BAR_STATES.containsKey(id) || PLAYER_JUMPS.containsKey(id);
    }

    private static boolean needsLifecycleReset(Player player) {
        return !player.level().isClientSide && (GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM
                || hasTransientState(player));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && needsLifecycleReset(player)) {
            cancel(player);
            TerragolemOverheatManager.clearHeat(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTravel(EntityTravelToDimensionEvent event) {
        if (event.getEntity() instanceof Player player && needsLifecycleReset(player)) cancel(player);
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (needsLifecycleReset(event.getEntity())) cancel(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (needsLifecycleReset(event.getEntity())) cancel(event.getEntity());
    }

    private static void cancel(Player player, boolean expired) {
        if (READY_UP_PLAYERS.remove(player.getUUID()) == null) return;
        AbilityHandler.setPrimaryCooldown(player);
        removeReadyUpAttributes(player);
        ACTION_BAR_STATES.remove(player.getUUID());
        clearActionBar(player);
        if (expired) {
            spawnReleaseBurst(player);
        }
        sync(player, false);
    }

    public static boolean isReadyUp(UUID uuid) {
        return READY_UP_PLAYERS.containsKey(uuid);
    }

    public static boolean isHeld(UUID uuid) {
        return HELD_PLAYERS.containsKey(uuid);
    }

    public static boolean isInAftermath(UUID uuid) {
        return AFTERMATH_PLAYERS.containsKey(uuid);
    }

    public static boolean isInBigStun(UUID uuid) {
        return BIG_STUN_PLAYERS.containsKey(uuid);
    }

    public static int getRemainingTicks(Player player) {
        Long start = READY_UP_PLAYERS.get(player.getUUID());
        if (start == null) return 0;
        return Math.max(0, (int) (READY_UP_DURATION_TICKS - (player.level().getGameTime() - start)));
    }

    public static int getFullyChargedSegments(Player player) {
        Long start = READY_UP_PLAYERS.get(player.getUUID());
        if (start == null) return 0;
        long elapsed = player.level().getGameTime() - start;
        return (int) Math.min(SEGMENTS, Math.max(0, elapsed / (CHARGE_TICKS / SEGMENTS)));
    }

    private static boolean canStartBeam(Player player) {
        UUID id = player.getUUID();
        return !player.level().isClientSide && player.isAlive() && !player.isSpectator()
                && GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM && !TerraArmorManager.isActive(player)
                && !TerragolemOverheatManager.isPrimaryLocked(id) && !isReadyUp(id) && !isHeld(id)
                && !isInAftermath(id) && !isInBigStun(id);
    }

    public static void cancelPrimary(Player player) {
        cancel(player, false);
    }

    public static void releasePrimary(Player player) {
        if (!isReadyUp(player.getUUID())) return;
        if (TerraArmorManager.isActive(player) || TerragolemOverheatManager.isPrimaryLocked(player.getUUID())) {
            cancelPrimary(player);
        } else if (getRemainingTicks(player) == 0) {
            timeout(player);
        } else {
            firePrimary(player);
        }
    }

    private static void firePrimary(Player player) {
        TerragolemRepairManager.interrupt(player);
        int segments = Math.max(1, getFullyChargedSegments(player));
        boolean jumpBoost = isAirborneFromPlayerJump(player);
        TerragolemAbilityFuelManager.consumeBurst(player, segments);
        // Ends the ready-up vfx and charge bar, plays the flash release burst.
        cancel(player, true);
        TerragolemSoundManager.burst(player, (segments - 1) / (float) (SEGMENTS - 1));
        // Single-tick burst beam raycast.
        fireBurstBeam(player, segments);
        spawnGroundDustPillar(player);
        // Burst heat scaled by the charged segment tier.
        TerragolemOverheatManager.addBurstHeat(player, segments);
        // Overheat backlash can kill the player synchronously; do not recreate cleared state.
        if (!player.isAlive()) return;
        if (!player.isShiftKeyDown()) {
            Vec3 look = player.getLookAngle();
            double strength = jumpBoost ? (segments <= 2 ? 0.7 : segments <= 4 ? 1.0 : 1.3)
                    : (segments <= 2 ? 0.6 : segments <= 4 ? 1.0 : 1.5);
            // Full aimed propulsion is reserved for a real player-jump flight. Otherwise retain the
            // original horizontal recoil and small upward kick.
            Vec3 recoil = jumpBoost ? look.scale(-strength)
                    : new Vec3(-look.x * strength, 0.2 * strength, -look.z * strength);
            player.addDeltaMovement(recoil);
            if (jumpBoost && player.getDeltaMovement().y > 0) {
                player.setOnGround(false);
                player.fallDistance = 0;
            }
            player.hurtMarked = true;
            player.hasImpulse = true;
        }
        // Post-release stun: 1.5 seconds regardless of charged segments.
        AFTERMATH_PLAYERS.put(player.getUUID(), player.level().getGameTime() + 30);
        applyStunAttributes(player, -0.6);
    }

    // Charged primary: single-tick raycast beam (100 blocks, stopped by block/entity
    // collision), damage and knockback scaled by the charged segments.
    private static void fireBurstBeam(Player player, int segments) {
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        double range = 100.0;
        Vec3 maxEnd = start.add(look.scale(range));

        BlockHitResult blockHit = player.level().clip(new ClipContext(
                start, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double dist = blockHit.getLocation().distanceTo(start);

        AABB searchBox = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player.level(), player, start, maxEnd, searchBox,
                e -> !e.isSpectator() && e.isPickable() && e != player);

        LivingEntity target = null;
        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity le) {
            double entityDist = entityHit.getLocation().distanceTo(start);
            if (entityDist < dist) {
                dist = entityDist;
                target = le;
            }
        }

        Vec3 end = start.add(look.scale(dist));
        if (target == null) BeamManager.spawnBlockImpactSmoke(player, blockHit);
        if (target != null || blockHit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            if (player.level() instanceof ServerLevel level) {
                TerragolemSoundManager.playAt(level, end, SoundEvents.DEEPSLATE_BREAK, 0.85f, 0.65f);
                TerragolemSoundManager.playAt(level, end, SoundEvents.ZOMBIE_VILLAGER_CURE, 0.75f, 1.85f);
            }
        }
        boolean impact = target != null;
        if (target != null) {
            // 2 damage (1 heart) per charged segment.
            target.hurt(player.damageSources().playerAttack(player), 2.0f * segments);
            // Knockback along the beam: 1-2 low, 3-4 medium, 5-6 high.
            float knockback = segments <= 2 ? 0.5f : segments <= 4 ? 1.0f : 1.5f;
            target.setDeltaMovement(target.getDeltaMovement().add(look.x * knockback, 0.25 * knockback, look.z * knockback));
            target.hurtMarked = true;
        }

        if (impact && player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FLASH, end.x, end.y, end.z,
                    1, 0.0, 0.0, 0.0, 0.0);
        }

        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new TerragolemBeamBurstPayload(player.getUUID(), segments, end.x, end.y, end.z, impact));
    }

    private static void spawnGroundDustPillar(Player player) {
        if (!(player.level() instanceof ServerLevel serverLevel)) return;
        BlockPos groundPos = BlockPos.containing(
                player.getX(), player.getBoundingBox().minY - 0.05, player.getZ());
        BlockState groundState = serverLevel.getBlockState(groundPos);
        if (groundState.isAir()) {
            groundState = serverLevel.getBlockState(groundPos.below());
        }
        if (groundState.isAir()) return;

        // One batched packet creates a compact, roughly circular 3x3-footprint pillar.
        serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.DUST_PILLAR, groundState),
                player.getX(), player.getBoundingBox().minY + 0.05, player.getZ(),
                30, 1.25, 0.08, 1.25, 0.12);
    }

    public static void startHold(Player player) {
        if (!canStartBeam(player) || net.sonflowers.jeecore.core.skilltree.Skills.blocksSecondary(player)
                || !AbilityHandler.canUseSecondary(player)) return;
        TerragolemRepairManager.interrupt(player);
        // Knockback recoil opposite the player's facing (ignored while sneaking).
        if (!player.isShiftKeyDown()) {
            Vec3 look = player.getLookAngle();
            player.addDeltaMovement(new Vec3(-look.x * 0.8, 0.16, -look.z * 0.8));
            player.hurtMarked = true;
        }
        applyStunAttributes(player, -0.6);
        boolean altLoop = player.getRandom().nextBoolean();
        HELD_PLAYERS.put(player.getUUID(), altLoop);
        BeamManager.setBeaming(player, true);
        spawnReleaseBurst(player);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new TerragolemFlareHoldPayload(player.getUUID(), true, HELD_FLARE_CHARGE, altLoop, true));
    }

    private static void releaseHold(Player player) {
        if (HELD_PLAYERS.remove(player.getUUID()) == null) return;
        TerragolemRepairManager.interrupt(player);
        BeamManager.setBeaming(player, false);
        AbilityHandler.setSecondaryCooldown(player);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new TerragolemFlareHoldPayload(player.getUUID(), false, 0.0f, false, false));
        TerragolemSoundManager.play(player, ModSounds.TERRAGOLEM_SECONDARY_BEAM_RELEASE.get(), 1.0f, 1.0f);
        TerragolemSoundManager.play(player, SoundEvents.BEACON_DEACTIVATE, 0.65f, 0.75f);
        TerragolemSoundManager.play(player, SoundEvents.FIRE_EXTINGUISH, 0.40f, 0.65f);
        // Keep the two-second aftermath after ending a sustained beam.
        AFTERMATH_PLAYERS.put(player.getUUID(), player.level().getGameTime() + 40);
        applyStunAttributes(player, -0.6);
    }

    /**
     * Force-releases a held beam, e.g. when the overheat cap is reached.
     */
    public static void forceReleaseHold(Player player) {
        releaseHold(player);
    }

    // Timeout after the warning blinks: bigger stun, nausea, and a client-side flash/fov hit.
    private static void timeout(Player player) {
        if (player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(sp,
                    new net.sonflowers.jeecore.gene.terragolem.network.TerragolemMalfunctionPayload(
                            sp.getUUID(), -1.0f, BIG_STUN_TICKS));
        }
        TerragolemSoundManager.play(player, ModSounds.TERRAGOLEM_PRIMARY_TIMEOUT.get(), 1.0f, 1.0f);
        TerragolemAbilityFuelManager.consume(player, TerragolemAbilityFuelManager.TIMEOUT_HUNGER_COST);
        cancel(player, true);
        applyBigStun(player);
        // 8 seconds of extreme nausea, without visible potion particles or HUD icon.
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 3, false, false, false));
        if (player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, new TerragolemBigStunPayload());
        }
    }

    /**
     * Applies heavy slowness and jump lock for the supplied duration; also used by overheating.
     */
    public static void applyBigStun(Player player) {
        applyBigStun(player, BIG_STUN_TICKS, -0.85);
    }

    public static void applyBigStun(Player player, int ticks, double speedAmount) {
        BIG_STUN_PLAYERS.put(player.getUUID(), player.level().getGameTime() + ticks);
        applyStunAttributes(player, speedAmount);
    }

    private static void sendActionBar(Player player, long elapsed) {
        if (elapsed < CHARGE_TICKS) {
            int visualState = getChargeBarVisualState(elapsed);
            Integer previousState = ACTION_BAR_STATES.get(player.getUUID());
            if (previousState != null && previousState == visualState) return;
            ACTION_BAR_STATES.put(player.getUUID(), visualState);
            // Charging phase: yellow bar filling segment by segment.
            double charge = (double) elapsed / CHARGE_TICKS;
            StringBuilder bar = new StringBuilder("[");
            for (int i = 0; i < SEGMENTS; i++) {
                double segmentProgress = Math.max(0.0, Math.min(1.0, charge * SEGMENTS - i));
                if (segmentProgress <= 0.0) bar.append('░');
                else if (segmentProgress < 1.0 / 3.0) bar.append('▒');
                else if (segmentProgress < 2.0 / 3.0) bar.append('▓');
                else bar.append('█');
            }
            bar.append(']');
            // Yellow while charging, green once at least 3 segments are fully charged.
            int segments = (int) Math.min(SEGMENTS, elapsed / (CHARGE_TICKS / SEGMENTS));
            ChatFormatting color = segments >= 3 ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
            player.displayClientMessage(Component.literal(bar.toString()).withStyle(color), true);
        } else {
            // Warning phase: fully charged bar blinks red with warning signs.
            boolean visible = (elapsed / BLINK_INTERVAL) % 2 == 0;
            int visualState = visible ? 101 : 100;
            Integer previousState = ACTION_BAR_STATES.get(player.getUUID());
            if (previousState != null && previousState == visualState) return;
            ACTION_BAR_STATES.put(player.getUUID(), visualState);
            if (visible) {
                player.displayClientMessage(Component.literal("⚠ [██████] ⚠").withStyle(ChatFormatting.RED), true);
            } else {
                clearActionBar(player);
            }
        }
    }

    private static int getChargeBarVisualState(long elapsed) {
        int state = elapsed >= CHARGE_TICKS / 2 ? 1 : 0;
        double charge = (double) elapsed / CHARGE_TICKS;
        for (int i = 0; i < SEGMENTS; i++) {
            double progress = Math.max(0.0, Math.min(1.0, charge * SEGMENTS - i));
            int shade = progress <= 0.0 ? 0 : progress < 1.0 / 3.0 ? 1 : progress < 2.0 / 3.0 ? 2 : 3;
            state |= shade << (1 + i * 2);
        }
        return state;
    }

    private static void clearActionBar(Player player) {
        player.displayClientMessage(Component.empty(), true);
    }

    private static void spawnReleaseBurst(Player player) {
        if (!(player.level() instanceof ServerLevel serverLevel)) return;
        serverLevel.sendParticles(ParticleTypes.FLASH,
                player.getX(), player.getY() + 2.0, player.getZ(),
                1, 0, 0, 0, 0);
    }

    private static void applyChargeAttributes(Player player) {
        applyStunAttributes(player, -0.95);
        if (!BIG_STUN_PLAYERS.containsKey(player.getUUID())) {
            AttributeInstance jumpStrength = player.getAttribute(Attributes.JUMP_STRENGTH);
            if (jumpStrength != null) jumpStrength.removeModifier(READY_UP_NO_JUMP_ID);
        }
        restrainChargeMovement(player);
    }

    private static void restrainChargeMovement(Player player) {
        player.setDeltaMovement(limitChargeMotion(player.getDeltaMovement()));
        player.setSprinting(false);
    }

    public static Vec3 limitChargeMotion(Vec3 movement) {
        double horizontal = movement.horizontalDistance();
        if (horizontal <= CHARGE_HORIZONTAL_LIMIT) return movement;
        double scale = CHARGE_HORIZONTAL_LIMIT / horizontal;
        return new Vec3(movement.x * scale, movement.y, movement.z * scale);
    }

    @SubscribeEvent
    public static void onChargingPlayerTick(PlayerTickEvent.Post event) {
        if (!event.getEntity().level().isClientSide) {
            isAirborneFromPlayerJump(event.getEntity()); // Reconcile landing/lifecycle even outside charging.
            if (isReadyUp(event.getEntity().getUUID())) restrainChargeMovement(event.getEntity());
        }
    }

    public static void recordPlayerJump(ServerPlayer player) {
        if (player.isAlive() && !player.hasDisconnected() && player.onGround()
                && GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM && !usesOtherFlight(player)) {
            PLAYER_JUMPS.put(player.getUUID(), new JumpFlight(player));
        }
    }

    private static boolean usesOtherFlight(Player player) {
        return player.getAbilities().flying || player.isFallFlying() || player.isPassenger()
                || player.isInWater() || player.isInLava();
    }

    private static boolean isAirborneFromPlayerJump(Player player) {
        JumpFlight flight = PLAYER_JUMPS.get(player.getUUID());
        if (flight == null) return false;
        boolean invalid = flight.entityId != player.getId() || flight.dimension != player.level().dimension()
                || !player.isAlive() || GeneHelper.getPlayerGene(player) != Gene.TERRAGOLEM || usesOtherFlight(player);
        if (invalid || (player.onGround() && (flight.leftGround || player.level().getGameTime() - flight.started > 2))) {
            PLAYER_JUMPS.remove(player.getUUID());
            return false;
        }
        if (player.onGround()) return false;
        flight.leftGround = true;
        return true;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        PLAYER_JUMPS.clear();
    }

    @SubscribeEvent
    public static void onChargingJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof Player player && isReadyUp(player.getUUID())) {
            // Limit sprint-jump momentum to the same tiny shuffle speed.
            restrainChargeMovement(player);
        }
    }

    private static void applyStunAttributes(Player player, double speedAmount) {
        AttributeInstance moveSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (moveSpeed != null) {
            moveSpeed.removeModifier(READY_UP_SLOWDOWN_ID);
            moveSpeed.addTransientModifier(new AttributeModifier(READY_UP_SLOWDOWN_ID, speedAmount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        AttributeInstance jumpStrength = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jumpStrength != null) {
            jumpStrength.removeModifier(READY_UP_NO_JUMP_ID);
            // Zeroes out jump power entirely, preventing jumping while stunned.
            jumpStrength.addTransientModifier(new AttributeModifier(READY_UP_NO_JUMP_ID, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static void removeReadyUpAttributes(Player player) {
        AttributeInstance moveSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (moveSpeed != null) moveSpeed.removeModifier(READY_UP_SLOWDOWN_ID);
        AttributeInstance jumpStrength = player.getAttribute(Attributes.JUMP_STRENGTH);
        if (jumpStrength != null) jumpStrength.removeModifier(READY_UP_NO_JUMP_ID);
    }

    private static void sync(Player player, boolean active) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new TerragolemReadyUpStatePayload(player.getUUID(), active));
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        // Sync all currently readying-up players to the newly joined player.
        if (event.getEntity() instanceof ServerPlayer sp) {
            for (UUID uuid : READY_UP_PLAYERS.keySet()) {
                PacketDistributor.sendToPlayer(sp, new TerragolemReadyUpStatePayload(uuid, true));
            }
        }
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer observer) || !(event.getTarget() instanceof ServerPlayer player)) return;
        Boolean altLoop = HELD_PLAYERS.get(player.getUUID());
        if (altLoop != null) {
            PacketDistributor.sendToPlayer(observer,
                    new TerragolemFlareHoldPayload(player.getUUID(), true, HELD_FLARE_CHARGE, altLoop, false));
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (needsLifecycleReset(event.getEntity())) cancel(event.getEntity());
    }
}
