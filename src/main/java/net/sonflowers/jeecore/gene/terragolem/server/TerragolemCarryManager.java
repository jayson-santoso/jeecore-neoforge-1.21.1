package net.sonflowers.jeecore.gene.terragolem.server;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.terragolem.TerragolemCarryPose;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemCarryStatePayload;

/** Attaches one real mob to a Terragolem while the client's Use button stays down. */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class TerragolemCarryManager {
    private static final int NORMAL_HOLD_TICKS = 80;
    private static final int ARMORED_HOLD_TICKS = 140;
    private static final int NORMAL_GRAB_COOLDOWN_TICKS = 160;
    private static final int ARMORED_GRAB_COOLDOWN_TICKS = 80;
    private static final AttributeModifier CARRY_SPEED = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_carry_speed"),
            -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final AttributeModifier CARRY_JUMP_LOCK = new AttributeModifier(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_carry_jump_lock"),
            -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final Map<ServerPlayer, Carry> HELD = new IdentityHashMap<>();
    private static final Map<Mob, ServerPlayer> HOLDERS = new IdentityHashMap<>();
    private static final Map<ServerPlayer, Long> LAST_NORMAL_USE = new WeakHashMap<>();
    private static final Map<UUID, Long> NEXT_GRAB = new HashMap<>();
    private static boolean redirectingDamage;

    private static final class Carry {
        final Mob mob;
        int ticks;
        int limitTicks;

        Carry(Mob mob, int limitTicks) {
            this.mob = mob;
            this.limitTicks = limitTicks;
        }
    }

    private TerragolemCarryManager() {}

    public static boolean isCarried(Mob mob) {
        return !mob.level().isClientSide && HOLDERS.containsKey(mob);
    }

    public static boolean isJumpLocked(Player player) {
        return player.getAttribute(Attributes.JUMP_STRENGTH).hasModifier(CARRY_JUMP_LOCK.id());
    }

    public static void noteNormalUse(ServerPlayer player) {
        if (GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM) {
            LAST_NORMAL_USE.put(player, player.serverLevel().getGameTime());
        }
    }

    public static void tryPickup(ServerPlayer player, int mobId) {
        if (!canCarry(player) || HELD.containsKey(player)
                || TerragolemFuelManager.isFuel(player.getMainHandItem())) return;
        if (grabClock(player) < NEXT_GRAB.getOrDefault(player.getUUID(), 0L)) return;
        Long usedAt = LAST_NORMAL_USE.get(player);
        if (usedAt != null && player.serverLevel().getGameTime() - usedAt <= 2) return;
        if (!(player.serverLevel().getEntity(mobId) instanceof Mob mob) || HOLDERS.containsKey(mob)
                || !canBeCarried(mob) || !player.canInteractWithEntity(mob.getBoundingBox(), 0)
                || !player.hasLineOfSight(mob)) return;

        Vec3 position = TerragolemCarryPose.position(player, mob, player.position(), player.getYRot());
        if (!hasRoom(player, mob, position)) return;
        Carry carry = new Carry(mob, holdLimitTicks(player));
        HELD.put(player, carry);
        HOLDERS.put(mob, player);
        player.getAttribute(Attributes.MOVEMENT_SPEED).addOrUpdateTransientModifier(CARRY_SPEED);
        player.getAttribute(Attributes.JUMP_STRENGTH).addOrUpdateTransientModifier(CARRY_JUMP_LOCK);
        moveToAnchor(player, mob, position);
        syncCarry(player, carry);
        TerragolemSoundManager.play(player, SoundEvents.LEASH_KNOT_PLACE, 1.0f, 0.5f);
    }

    public static void release(ServerPlayer player) {
        Carry carry = HELD.remove(player);
        if (carry == null) return;
        long now = grabClock(player);
        NEXT_GRAB.values().removeIf(readyAt -> readyAt <= now);
        int cooldownTicks = TerraArmorManager.isActive(player) ? ARMORED_GRAB_COOLDOWN_TICKS : NORMAL_GRAB_COOLDOWN_TICKS;
        NEXT_GRAB.put(player.getUUID(), now + cooldownTicks);
        Mob mob = carry.mob;
        HOLDERS.remove(mob);
        player.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(CARRY_SPEED);
        player.getAttribute(Attributes.JUMP_STRENGTH).removeModifier(CARRY_JUMP_LOCK);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.fallDistance = 0;
        if (!player.isRemoved()) syncCarry(player, null);
        if (player.isAlive() && mob.isAlive() && player.level() == mob.level()) {
            TerragolemSoundManager.play(player, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0f, 0.8f);
        }
    }

    private static TerragolemCarryStatePayload carryState(ServerPlayer player, Carry carry) {
        return carry == null
                ? new TerragolemCarryStatePayload(player.getId(), -1, 0, 0)
                : new TerragolemCarryStatePayload(player.getId(), carry.mob.getId(), carry.ticks, carry.limitTicks);
    }

    private static void syncCarry(ServerPlayer player, Carry carry) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, carryState(player, carry));
    }

    private static int holdLimitTicks(ServerPlayer player) {
        return TerraArmorManager.isActive(player) ? ARMORED_HOLD_TICKS : NORMAL_HOLD_TICKS;
    }

    private static long grabClock(ServerPlayer player) {
        return player.serverLevel().getServer().overworld().getGameTime();
    }

    private static boolean canCarry(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isSleeping()
                && !player.isPassenger() && !player.isFallFlying() && !player.isUsingItem()
                && player.containerMenu == player.inventoryMenu && player.getOffhandItem().isEmpty()
                && GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM;
    }

    private static boolean canBeCarried(Mob mob) {
        return mob.isAlive() && !mob.isRemoved() && mob.isPickable() && !mob.isPassenger()
                && !mob.isVehicle() && !mob.isLeashed()
                && mob.getBbWidth() < EntityType.IRON_GOLEM.getWidth()
                && mob.getBbHeight() < EntityType.IRON_GOLEM.getHeight();
    }

    private static boolean hasRoom(ServerPlayer player, Mob mob, Vec3 position) {
        var level = player.serverLevel();
        AABB box = mob.getBoundingBox().move(position.subtract(mob.position()));
        return level.hasChunkAt(BlockPos.containing(position)) && level.getWorldBorder().isWithinBounds(box)
                && level.noCollision(mob, box)
                && level.clip(new ClipContext(player.getEyePosition(), box.getCenter(),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    private static void moveToAnchor(ServerPlayer player, Mob mob, Vec3 position) {
        mob.setPos(position.x, position.y, position.z);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.fallDistance = 0;
        TerragolemCarryPose.faceOutward(mob, player.getYRot());
    }

    private static boolean isValidCarry(ServerPlayer player, Mob mob) {
        return canCarry(player) && canBeCarried(mob) && player.level() == mob.level();
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Carry carry = HELD.get(player);
        if (carry == null) return;
        Mob mob = carry.mob;
        Vec3 position = TerragolemCarryPose.position(player, mob, player.position(), player.getYRot());
        if (!isValidCarry(player, mob) || !hasRoom(player, mob, position)) {
            release(player);
            return;
        }
        int limitTicks = holdLimitTicks(player);
        if (++carry.ticks >= limitTicks) {
            release(player);
            return;
        }
        if (carry.limitTicks != limitTicks) {
            carry.limitTicks = limitTicks;
            syncCarry(player, carry);
        }
        moveToAnchor(player, mob, position);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void shieldHit(LivingIncomingDamageEvent event) {
        if (redirectingDamage || event.getAmount() <= 0 || !(event.getEntity() instanceof ServerPlayer player)) return;
        Carry carry = HELD.get(player);
        if (carry == null || !isValidCarry(player, carry.mob)) return;
        Mob mob = carry.mob;
        var source = event.getSource();
        if (source.getEntity() == player || source.getEntity() == mob) return;
        if (source.getEntity() == null && !source.is(DamageTypeTags.IS_PROJECTILE)
                && !source.is(DamageTypeTags.IS_EXPLOSION)) return;

        redirectingDamage = true;
        try {
            if (mob.hurt(source, event.getAmount())) event.setCanceled(true);
        } finally {
            redirectingDamage = false;
        }
    }

    @SubscribeEvent
    public static void onTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer observer)) return;
        if (event.getTarget() instanceof ServerPlayer holder) {
            Carry carry = HELD.get(holder);
            if (carry != null) PacketDistributor.sendToPlayer(observer, carryState(holder, carry));
        } else if (event.getTarget() instanceof Mob mob) {
            ServerPlayer holder = HOLDERS.get(mob);
            if (holder != null) PacketDistributor.sendToPlayer(observer, carryState(holder, HELD.get(holder)));
        }
    }

    private static void releaseFor(Entity entity) {
        if (entity instanceof ServerPlayer holder) release(holder);
        else if (entity instanceof Mob mob) {
            ServerPlayer holder = HOLDERS.get(mob);
            if (holder != null) release(holder);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) { releaseFor(event.getEntity()); }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTravel(EntityTravelToDimensionEvent event) { releaseFor(event.getEntity()); }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) { releaseFor(event.getEntity()); }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) release(player);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        NEXT_GRAB.clear();
    }
}
