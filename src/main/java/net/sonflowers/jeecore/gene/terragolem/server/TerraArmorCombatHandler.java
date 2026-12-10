package net.sonflowers.jeecore.gene.terragolem.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.registry.ModMobEffects;
import net.sonflowers.jeecore.gene.terragolem.effect.ConcussionEffect;
import net.sonflowers.jeecore.gene.terragolem.network.TerraArmorShockwavePayload;
import net.minecraft.world.effect.MobEffectInstance;

/** Applies TerraArmor's damage buffer and melee-only piercing strike. */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class TerraArmorCombatHandler {
    private static final float DAMAGE_MULTIPLIER = 1.35f;
    private static final float SHOCKWAVE_DAMAGE_FRACTION = 0.5f;
    private static final double WAVE_RANGE = 4.0;
    private static final double WAVE_HALF_WIDTH = 1.0;
    private static final int MAX_TOTAL_TARGETS = 5;
    private static final int CONCUSSION_IMMUNITY_TICKS = 20;
    private static final ThreadLocal<Boolean> APPLYING_WAVE = ThreadLocal.withInitial(() -> false);
    private static final Map<DamageSource, Proc> PENDING_PROCS = new IdentityHashMap<>();
    private static final Map<UUID, Long> KNOCKBACK_MARKERS = new java.util.HashMap<>();
    private static final Map<UUID, Long> HEAT_BLOCKED_KNOCKBACK = new java.util.HashMap<>();
    private static final Map<UUID, Long> CONCUSSION_IMMUNITY = new java.util.HashMap<>();

    private record Proc(ServerPlayer attacker, LivingEntity target, float empoweredDamage, long createdAt) {}
    private record Candidate(LivingEntity entity, double distance, Vec3 center) {}

    private TerraArmorCombatHandler() {}

    public static void markHeatBlockedKnockback(ServerPlayer player) {
        HEAT_BLOCKED_KNOCKBACK.put(player.getUUID(), player.serverLevel().getGameTime() + 1);
    }

    @SubscribeEvent
    public static void incoming(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (event.getEntity() instanceof ServerPlayer recipient && TerraArmorManager.isActive(recipient)) {
            event.getContainer().addModifier(DamageContainer.Reduction.ABSORPTION, (container, vanillaAbsorption) -> {
                float healthBoundDamage = Math.max(0, container.getNewDamage() - vanillaAbsorption);
                float absorbed = TerraArmorManager.absorbDamage(recipient, healthBoundDamage);
                return vanillaAbsorption + absorbed;
            });
        }

        if (APPLYING_WAVE.get() || !(event.getSource().getEntity() instanceof ServerPlayer attacker)
                || event.getSource().getDirectEntity() != attacker || event.getEntity() == attacker
                || !(event.getEntity() instanceof LivingEntity target) || target instanceof Player
                || !TerraArmorManager.isActive(attacker)
                || !validVictim(attacker, target) || !isDirectMeleeTarget(attacker, target)
                || event.getAmount() <= 0) return;

        long now = attacker.serverLevel().getGameTime();
        PENDING_PROCS.entrySet().removeIf(entry -> entry.getValue().attacker.serverLevel() != attacker.serverLevel()
                || now - entry.getValue().createdAt > 2);
        KNOCKBACK_MARKERS.entrySet().removeIf(entry -> now > entry.getValue());
        KNOCKBACK_MARKERS.put(target.getUUID(), now + 1);

        if (attacker.getRandom().nextFloat() >= 0.40f) return;
        float empowered = event.getAmount() * DAMAGE_MULTIPLIER;
        event.setAmount(empowered);
        PENDING_PROCS.put(event.getSource(), new Proc(attacker, target, empowered, now));
    }

    @SubscribeEvent
    public static void afterDamage(LivingDamageEvent.Post event) {
        Proc proc = PENDING_PROCS.remove(event.getSource());
        if (proc == null || event.getNewDamage() <= 0 || !proc.attacker.isAlive()
                || !TerraArmorManager.isActive(proc.attacker)) return;
        if (applyConcussion(proc.attacker, event.getEntity())) {
            propelAwayFrom(proc.attacker, event.getEntity(), 0.9, 0.3);
        }
        event.getEntity().level().playSound(null, event.getEntity().blockPosition(),
                SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.BLOCKS, 1.6f, 1.25f);
        event.getEntity().level().playSound(null, event.getEntity().blockPosition(),
                SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.BLOCKS, 1.25f, 1.35f);
        event.getEntity().level().playSound(null, event.getEntity().blockPosition(),
                SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.BLOCKS, 1.15f, 1.85f);
        sendShockwave(proc);
    }

    @SubscribeEvent
    public static void increaseKnockback(LivingKnockBackEvent event) {
        long now = event.getEntity().level().getGameTime();
        Long heatAbsorbed = HEAT_BLOCKED_KNOCKBACK.remove(event.getEntity().getUUID());
        if (heatAbsorbed != null && now <= heatAbsorbed) {
            event.setStrength(0.0f);
            return;
        }
        Long expires = KNOCKBACK_MARKERS.remove(event.getEntity().getUUID());
        if (expires != null && now <= expires) event.setStrength(event.getStrength() * 1.35f);
    }

    private static void sendShockwave(Proc proc) {
        ServerPlayer attacker = proc.attacker;
        LivingEntity primary = proc.target;
        if (!(attacker.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        Vec3 start = primary.position().add(0, primary.getBbHeight() * 0.5, 0);
        Vec3 direction = primary.position().subtract(attacker.position()).multiply(1, 0, 1);
        if (direction.lengthSqr() < 1.0e-6) direction = attacker.getLookAngle().multiply(1, 0, 1);
        if (direction.lengthSqr() < 1.0e-6) return;
        direction = direction.normalize();
        PacketDistributor.sendToPlayersNear(level, null, start.x, start.y, start.z, 48,
                new TerraArmorShockwavePayload(start, direction, (float) WAVE_RANGE, (float) (2 * WAVE_HALF_WIDTH)));
        emitDustBackblow(level, primary, direction);
        Vec3 end = start.add(direction.scale(WAVE_RANGE));
        AABB area = new AABB(start, end).inflate(WAVE_HALF_WIDTH, 1.5, WAVE_HALF_WIDTH);
        ArrayList<Candidate> candidates = new ArrayList<>();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> !(entity instanceof Player) && entity != attacker && entity != primary && validVictim(attacker, entity))) {
            Vec3 center = target.position().add(0, target.getBbHeight() * 0.5, 0);
            Vec3 offset = center.subtract(start);
            double along = offset.x * direction.x + offset.z * direction.z;
            if (along <= 0 || along > WAVE_RANGE || Math.abs(offset.y) > 1.5) continue;
            double sideX = offset.x - direction.x * along;
            double sideZ = offset.z - direction.z * along;
            if (sideX * sideX + sideZ * sideZ > WAVE_HALF_WIDTH * WAVE_HALF_WIDTH) continue;
            BlockHitResult obstruction = level.clip(new ClipContext(start, center,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker));
            if (obstruction.getType() != HitResult.Type.MISS) continue;
            candidates.add(new Candidate(target, along, center));
        }
        candidates.sort(Comparator.comparingDouble(Candidate::distance));
        int remainingTargets = MAX_TOTAL_TARGETS - 1; // The directly struck mob counts toward the cap.
        for (Candidate candidate : candidates) {
            if (remainingTargets-- <= 0) break;
            LivingEntity target = candidate.entity;
            APPLYING_WAVE.set(true);
            boolean damaged;
            try {
                damaged = target.hurt(attacker.damageSources().playerAttack(attacker),
                        proc.empoweredDamage * SHOCKWAVE_DAMAGE_FRACTION);
            } finally {
                APPLYING_WAVE.set(false);
            }
            if (!damaged || !target.isAlive() || !applyConcussion(attacker, target)) continue;
            propel(target, direction, 0.9, 0.3);
        }
    }

    private static void emitDustBackblow(net.minecraft.server.level.ServerLevel level, LivingEntity primary,
                                         Vec3 direction) {
        for (int i = 0; i < 8; i++) {
            double distance = 0.3 + i * 0.5;
            double x = primary.getX() + direction.x * distance;
            double z = primary.getZ() + direction.z * distance;
            BlockPos ground = BlockPos.containing(x, primary.getY() - 0.02, z);
            int searched = 0;
            while (searched++ < 3 && (level.getBlockState(ground).isAir()
                    || level.getBlockState(ground).getCollisionShape(level, ground).isEmpty())) ground = ground.below();
            var state = level.getBlockState(ground);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            var shape = state.getCollisionShape(level, ground);
            if (shape.isEmpty()) continue;
            double surfaceY = ground.getY() + shape.max(Direction.Axis.Y);
            level.sendParticles(new BlockParticleOption(ParticleTypes.DUST_PILLAR, state), x, surfaceY + 0.02, z, 0,
                    direction.x * 0.45, 0.12, direction.z * 0.45, 1.0);
        }
    }

    private static void propelAwayFrom(ServerPlayer attacker, LivingEntity target, double horizontalSpeed, double lift) {
        Vec3 away = target.position().subtract(attacker.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1.0e-6) away = attacker.getLookAngle().multiply(1, 0, 1);
        if (away.lengthSqr() < 1.0e-6) return;
        propel(target, away.normalize(), horizontalSpeed, lift);
    }

    private static void propel(LivingEntity target, Vec3 direction, double horizontalSpeed, double lift) {
        Vec3 horizontal = direction.multiply(1, 0, 1).normalize();
        if (horizontal.lengthSqr() < 1.0e-6) return;
        Vec3 current = target.getDeltaMovement();
        target.setDeltaMovement(horizontal.x * horizontalSpeed, Math.max(current.y, lift),
                horizontal.z * horizontalSpeed);
        target.hurtMarked = true;
        target.hasImpulse = true;
    }

    private static boolean applyConcussion(ServerPlayer attacker, LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || target.hasEffect(ModMobEffects.CONCUSSION)) return false;
        long now = attacker.serverLevel().getGameTime();
        Long immuneUntil = CONCUSSION_IMMUNITY.get(target.getUUID());
        if (immuneUntil != null && now < immuneUntil) return false;
        CONCUSSION_IMMUNITY.entrySet().removeIf(entry -> now >= entry.getValue());
        if (!target.addEffect(new MobEffectInstance(ModMobEffects.CONCUSSION,
                TerragolemImpactManager.CONCUSSION_TICKS, 0, false, false, true), attacker)) return false;
        ConcussionEffect.restrain(target);
        CONCUSSION_IMMUNITY.put(target.getUUID(), now + TerragolemImpactManager.CONCUSSION_TICKS + CONCUSSION_IMMUNITY_TICKS);
        return true;
    }

    private static boolean validVictim(ServerPlayer attacker, LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || target == attacker || attacker.isAlliedTo(target)) return false;
        if (target instanceof Player && !attacker.serverLevel().getServer().isPvpAllowed()) return false;
        return true;
    }

    private static boolean isDirectMeleeTarget(ServerPlayer attacker, LivingEntity target) {
        Vec3 eye = attacker.getEyePosition();
        Vec3 look = attacker.getLookAngle().normalize();
        double reach = Math.max(3.0, attacker.entityInteractionRange());
        Vec3 end = eye.add(look.scale(reach));
        AABB search = new AABB(eye, end).inflate(1.0);
        LivingEntity first = null;
        double firstAlong = Double.POSITIVE_INFINITY;
        for (LivingEntity candidate : attacker.serverLevel().getEntitiesOfClass(LivingEntity.class, search,
                entity -> entity.isAlive() && entity != attacker && !entity.isSpectator())) {
            Vec3 center = candidate.position().add(0, candidate.getBbHeight() * 0.5, 0);
            Vec3 offset = center.subtract(eye);
            double along = offset.dot(look);
            if (along < 0 || along > reach || along >= firstAlong) continue;
            Vec3 closest = eye.add(look.scale(along));
            if (!candidate.getBoundingBox().inflate(0.15).contains(closest)) continue;
            BlockHitResult hit = attacker.serverLevel().clip(new ClipContext(eye, closest,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, attacker));
            if (hit.getType() != HitResult.Type.MISS) continue;
            first = candidate;
            firstAlong = along;
        }
        return first == target;
    }
}
