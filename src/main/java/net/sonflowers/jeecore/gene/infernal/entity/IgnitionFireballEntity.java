package net.sonflowers.jeecore.gene.infernal.entity;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.gene.infernal.network.IgnitionFireballVfxPayload;

public final class IgnitionFireballEntity extends ThrowableProjectile {
    private static final double BLAST_RADIUS = 2.2;
    private static final int MAX_FLIGHT_TICKS = 34;

    public IgnitionFireballEntity(EntityType<? extends IgnitionFireballEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected double getDefaultGravity() {
        return 0.08;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount >= MAX_FLIGHT_TICKS) discard();
    }

    @Override
    protected void onHit(HitResult hit) {
        if (isRemoved()) return;
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) return;

        Vec3 center = hit.getLocation();
        if (hit instanceof BlockHitResult block) {
            center = center.add(Vec3.atLowerCornerOf(block.getDirection().getNormal()).scale(0.065));
            var dust = new BlockParticleOption(ParticleTypes.DUST_PILLAR, level.getBlockState(block.getBlockPos()));
            level.sendParticles(dust, center.x, center.y, center.z, 10, 0.30, 0.08, 0.30, 0.12);
        }
        detonate(level, center);
        discard();
    }

    private void detonate(ServerLevel level, Vec3 center) {
        Entity owner = getOwner();
        var damage = level.damageSources().explosion(this, owner);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(BLAST_RADIUS), entity -> entity.isAlive() && entity != owner)) {
            if (owner instanceof Player attacker && target instanceof Player player && !attacker.canHarmPlayer(player)) continue;
            AABB bounds = target.getBoundingBox();
            Vec3 nearest = new Vec3(Mth.clamp(center.x, bounds.minX, bounds.maxX),
                    Mth.clamp(center.y, bounds.minY, bounds.maxY), Mth.clamp(center.z, bounds.minZ, bounds.maxZ));
            double distance = center.distanceTo(nearest);
            if (distance > BLAST_RADIUS || (distance > 0.025 && level.clip(new ClipContext(center, nearest,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS)) continue;
            double falloff = distance / BLAST_RADIUS;
            if (!target.hurt(damage, (float) Mth.lerp(falloff, 5, 1.5))) continue;
            target.igniteForSeconds(2);
            Vec3 towardBlast = center.subtract(target.position());
            if (towardBlast.horizontalDistanceSqr() < 0.0001) towardBlast = getDeltaMovement().scale(-1);
            if (towardBlast.horizontalDistanceSqr() >= 0.0001) {
                target.knockback(Mth.lerp(falloff, 0.26, 0.12), towardBlast.x, towardBlast.z);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.17, center.z, 2, 0.24, 0.09, 0.24, 0);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.DRAGON_FIREBALL_EXPLODE,
                SoundSource.PLAYERS, 0.9f, 1.45f);
        PacketDistributor.sendToPlayersNear(level, null, center.x, center.y, center.z, 48,
                IgnitionFireballVfxPayload.impact(center));
    }
}
