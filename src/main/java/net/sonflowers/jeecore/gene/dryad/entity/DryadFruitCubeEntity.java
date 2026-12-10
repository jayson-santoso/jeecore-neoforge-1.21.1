package net.sonflowers.jeecore.gene.dryad.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.gene.dryad.DryadFruitParticles;
import net.sonflowers.jeecore.gene.dryad.network.DryadFruitBouncePayload;
import net.sonflowers.jeecore.gene.dryad.DryadFruitFlight;
import net.sonflowers.jeecore.gene.dryad.server.DryadElixirManager;

public final class DryadFruitCubeEntity extends Entity {
    public static final float SIZE = 6 / 16.0f;
    private static final int LANDING_FUSE_TICKS = 10;
    public static final int BOUNCE_CONTACT_TICKS = 2;
    private static final long UNSET_TICK = -1;
    private static final EntityDataAccessor<Long> THROWN_AT =
            SynchedEntityData.defineId(DryadFruitCubeEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> LANDED_AT =
            SynchedEntityData.defineId(DryadFruitCubeEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> BOUNCED_AT =
            SynchedEntityData.defineId(DryadFruitCubeEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Direction> IMPACT_FACE =
            SynchedEntityData.defineId(DryadFruitCubeEntity.class, EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Integer> THROWER =
            SynchedEntityData.defineId(DryadFruitCubeEntity.class, EntityDataSerializers.INT);

    private BlockPos landingPos;
    private Vec3 lerpTarget = Vec3.ZERO;
    private int lerpSteps;

    public DryadFruitCubeEntity(EntityType<? extends DryadFruitCubeEntity> type, Level level) {
        super(type, level);
    }

    public void launch(int throwerId, DryadFruitFlight.Launch launch) {
        setPos(launch.position());
        setDeltaMovement(launch.velocity());
        entityData.set(THROWER, throwerId);
        entityData.set(THROWN_AT, level().getGameTime());
    }

    public int throwerId() {
        return entityData.get(THROWER);
    }

    public boolean hasLanded() {
        return entityData.get(LANDED_AT) != UNSET_TICK;
    }

    public boolean hasBounced() {
        return entityData.get(BOUNCED_AT) != UNSET_TICK;
    }

    public float bounceAge(float partialTick) {
        return hasBounced() ? Math.max(0, level().getGameTime() - entityData.get(BOUNCED_AT) + partialTick)
                : Float.POSITIVE_INFINITY;
    }

    public Direction impactFace() {
        return entityData.get(IMPACT_FACE);
    }

    public float flightAge(float partialTick) {
        return Math.max(0, level().getGameTime() - entityData.get(THROWN_AT) + partialTick);
    }

    public float landingAge(float partialTick) {
        return Math.max(0, level().getGameTime() - entityData.get(LANDED_AT) + partialTick);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(THROWN_AT, UNSET_TICK);
        builder.define(LANDED_AT, UNSET_TICK);
        builder.define(BOUNCED_AT, UNSET_TICK);
        builder.define(IMPACT_FACE, Direction.UP);
        builder.define(THROWER, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            if (lerpSteps > 0) {
                if (hasLanded() || bounceAge(0) < BOUNCE_CONTACT_TICKS) lerpSteps = 1;
                setPos(position().lerp(lerpTarget, 1.0 / lerpSteps--));
            }
            return;
        }

        if (entityData.get(THROWN_AT) == UNSET_TICK) {
            entityData.set(THROWN_AT, level.getGameTime());
        }

        if (hasLanded()) {
            if (landingAge(0) >= LANDING_FUSE_TICKS) {
                releaseAura(level, landingPos);
            }
            return;
        }

        // Briefly hold at contact while the fruit compresses; its reflected velocity is retained.
        if (bounceAge(0) < BOUNCE_CONTACT_TICKS) return;

        Vec3 current = position();
        Vec3 velocity = getDeltaMovement();
        Vec3 next = current.add(velocity);
        if (flightAge(0) > DryadFruitFlight.MAX_TICKS || next.y < level.getMinBuildHeight()) {
            releaseAura(level, blockPosition());
            return;
        }

        BlockHitResult hit = DryadFruitFlight.trace(level, current, next);
        if (hit.getType() == HitResult.Type.BLOCK) {
            Direction face = hit.getDirection();
            Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
            Vec3 contact = hit.getLocation().add(normal.scale(0.02));
            entityData.set(IMPACT_FACE, face);

            if (face == Direction.UP) {
                landingPos = hit.getBlockPos().relative(face);
                setPos(contact);
                setDeltaMovement(Vec3.ZERO);
                entityData.set(LANDED_AT, level.getGameTime());
            } else {
                // Position the flight center a half-cube away from the surface, then rebound.
                // Only an upward-facing surface can start the healing aura's landing fuse.
                setPos(contact.add(normal.scale(SIZE / 2)));
                setDeltaMovement(DryadFruitFlight.bounceVelocity(velocity, face));
                entityData.set(BOUNCED_AT, level.getGameTime());
                PacketDistributor.sendToPlayersTrackingEntity(this,
                        new DryadFruitBouncePayload(contact, face));
            }
            Vec3 cloudCenter = contact.add(normal.scale(0.13));
            level.sendParticles(DryadFruitParticles.IMPACT_CLOUD.get(), cloudCenter.x, cloudCenter.y, cloudCenter.z,
                    5, 0.09, 0.055, 0.09, 0.022);
            level.playSound(null, hit.getBlockPos(), SoundEvents.WOOD_BREAK, SoundSource.PLAYERS, 0.55f, 1.65f);
            return;
        }

        setPos(next);
        setDeltaMovement(DryadFruitFlight.nextVelocity(velocity));
    }

    private void releaseAura(ServerLevel level, BlockPos pos) {
        DryadElixirManager.createAura(level, pos);
        discard();
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        lerpTarget = new Vec3(x, y, z);
        lerpSteps = 2;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
