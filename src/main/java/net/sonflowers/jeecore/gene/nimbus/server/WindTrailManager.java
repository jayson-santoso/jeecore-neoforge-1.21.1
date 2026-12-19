package net.sonflowers.jeecore.gene.nimbus.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.nimbus.NimbusParticles;

/**
 * Emits server particles for gust-pushed living entities and clears their trail tags on expiry or
 * landing.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public class WindTrailManager {

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof LivingEntity entity)) return;

        if (!entity.level().isClientSide() && entity.getTags().contains("jeecore_pushed")) {
            int currentTimer = 0;
            int lifetime = 0;
            String foundTimerTag = null;
            String foundLifetimeTag = null;

            for (String tag : entity.getTags()) {
                if (tag.startsWith("trail_timer_")) {
                    foundTimerTag = tag;
                    currentTimer = Integer.parseInt(tag.substring(12));
                } else if (tag.startsWith("trail_lifetime_")) {
                    foundLifetimeTag = tag;
                    lifetime = Integer.parseInt(tag.substring(15));
                }
            }

            if (entity.level() instanceof ServerLevel serverLevel) {
                Vec3 backward = entity.getDeltaMovement().multiply(1, 0, 1).normalize().scale(-1);
                double spread = Math.clamp(entity.getBbWidth() * .4, .18, .6);
                for (int i = 0; i < 2; i++) {
                    float lerp = i / 2.0f;
                    double x = Mth.lerp(lerp, entity.xo, entity.getX());
                    double y = Mth.lerp(lerp, entity.yo, entity.getY());
                    double z = Mth.lerp(lerp, entity.zo, entity.getZ());
                    double angle = serverLevel.random.nextDouble() * Math.PI * 2;
                    double radius = Math.sqrt(serverLevel.random.nextDouble()) * spread;
                    double drift = .006 + serverLevel.random.nextDouble() * .006;
                    // Count zero sends the captured velocity directly, rather than random spread.
                    serverLevel.sendParticles(NimbusParticles.HOVER_CLOUD.get(),
                            x + Math.cos(angle) * radius, y + .02 + serverLevel.random.nextDouble() * .06,
                            z + Math.sin(angle) * radius, 0,
                            backward.x * drift, -.0005, backward.z * drift, 1);
                }
            }

            if (foundLifetimeTag != null) entity.removeTag(foundLifetimeTag);
            int newLifetime = lifetime + 1;
            entity.addTag("trail_lifetime_" + newLifetime);

            if (newLifetime > 60) {
                clearWindTags(entity, foundTimerTag, "trail_lifetime_" + newLifetime);
                return;
            }

            if (currentTimer > 0) {
                entity.removeTag(foundTimerTag);
                entity.addTag("trail_timer_" + (currentTimer - 1));
            } else {
                double speed = entity.getDeltaMovement().length();
                if (entity.onGround() || speed < 0.08) {
                    clearWindTags(entity, foundTimerTag, "trail_lifetime_" + newLifetime);
                }
            }
        }
    }

    private static void clearWindTags(LivingEntity entity, String timerTag, String lifeTag) {
        entity.removeTag("jeecore_pushed");
        if (timerTag != null) entity.removeTag(timerTag);
        if (lifeTag != null) entity.removeTag(lifeTag);
    }
}
