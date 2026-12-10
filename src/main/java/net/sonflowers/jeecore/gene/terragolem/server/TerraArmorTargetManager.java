package net.sonflowers.jeecore.gene.terragolem.server;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.sonflowers.jeecore.JeeCore;

/** Briefly redirects ordinary hostile mobs that are already fighting another player. */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class TerraArmorTargetManager {
    private static final double RADIUS = 10.0;
    private static final long LEASE_TICKS = 80;
    private static final Map<UUID, Lease> LEASES = new HashMap<>();

    private record Lease(Mob mob, UUID caster, long expiresAt) {}

    private TerraArmorTargetManager() {}

    public static void refresh(ServerPlayer caster) {
        if (!validCaster(caster)) return;
        long now = caster.serverLevel().getGameTime();
        removeExpired(now);
        AABB area = caster.getBoundingBox().inflate(RADIUS);
        for (Mob mob : caster.serverLevel().getEntitiesOfClass(Mob.class, area,
                mob -> ordinaryHostile(mob) && mob.getTarget() instanceof ServerPlayer target
                        && target != caster && validPlayerTarget(target) && !caster.isAlliedTo(target)
                        && mob.getSensing().hasLineOfSight(caster))) {
            Lease current = LEASES.get(mob.getUUID());
            if (current != null && !current.caster.equals(caster.getUUID())) continue;
            LEASES.put(mob.getUUID(), new Lease(mob, caster.getUUID(), now + LEASE_TICKS));
            if (mob.getTarget() != caster) mob.setTarget(caster);
        }
    }

    public static void tick(ServerPlayer caster) {
        long now = caster.serverLevel().getGameTime();
        removeExpired(now);
        if (now % 20 == 0) refresh(caster);
    }

    public static void clear(ServerPlayer caster) {
        UUID casterId = caster.getUUID();
        Iterator<Lease> iterator = LEASES.values().iterator();
        while (iterator.hasNext()) {
            Lease lease = iterator.next();
            if (!lease.caster.equals(casterId)) continue;
            iterator.remove();
            if (lease.mob.isAlive() && lease.mob.getTarget() == caster) lease.mob.setTarget(null);
        }
    }

    @SubscribeEvent
    public static void holdLease(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        Lease lease = LEASES.get(mob.getUUID());
        if (lease == null) return;
        ServerPlayer caster = mob.level().getServer() == null ? null : mob.level().getServer().getPlayerList().getPlayer(lease.caster);
        if (caster == null || !validCaster(caster) || caster.serverLevel() != mob.level()
                || mob.level().getGameTime() >= lease.expiresAt) {
            LEASES.remove(mob.getUUID());
            return;
        }
        if (event.getNewAboutToBeSetTarget() != caster) event.setNewAboutToBeSetTarget(caster);
    }

    private static void removeExpired(long now) {
        Iterator<Map.Entry<UUID, Lease>> iterator = LEASES.entrySet().iterator();
        while (iterator.hasNext()) {
            Lease lease = iterator.next().getValue();
            if (lease.mob.isAlive() && now < lease.expiresAt) continue;
            iterator.remove();
            var server = lease.mob.level().getServer();
            ServerPlayer caster = server == null ? null : server.getPlayerList().getPlayer(lease.caster);
            if (lease.mob.isAlive() && caster != null && lease.mob.getTarget() == caster) lease.mob.setTarget(null);
        }
    }

    private static boolean ordinaryHostile(Mob mob) {
        return mob instanceof Enemy && mob.getType() != EntityType.WARDEN
                && mob.getType() != EntityType.ENDER_DRAGON
                && !(mob instanceof WitherBoss) && mob.getType() != EntityType.PIGLIN
                && mob.getType() != EntityType.PIGLIN_BRUTE;
    }

    private static boolean validCaster(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative()
                && TerraArmorManager.isActive(player);
    }

    private static boolean validPlayerTarget(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isCreative();
    }
}
