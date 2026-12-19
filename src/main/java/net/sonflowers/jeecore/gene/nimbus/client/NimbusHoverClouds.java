package net.sonflowers.jeecore.gene.nimbus.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.nimbus.NimbusParticles;
import net.sonflowers.jeecore.gene.nimbus.server.CloudManager;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class NimbusHoverClouds {
    private static Set<UUID> hovering = new HashSet<>();
    private static ClientLevel level;
    private NimbusHoverClouds() {}

    private static boolean isHovering(Player player) {
        return player.isAlive() && !player.isSpectator() && player.isShiftKeyDown() && !player.onGround()
                && GeneHelper.getPlayerGene(player) == Gene.NIMBUS && !player.isFallFlying()
                && !player.getAbilities().flying && !player.isPassenger()
                && !player.isInWaterOrBubble() && !player.isInLava()
                && !CloudManager.isClouded(player.getUUID());
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (level != mc.level) { hovering.clear(); level = mc.level; }
        if (level == null || mc.player == null || mc.isPaused()) return;
        Set<UUID> active = new HashSet<>();
        for (Player player : level.players()) {
            if (player.distanceToSqr(mc.player) > 48 * 48 || !isHovering(player)) continue;
            active.add(player.getUUID());
            if (!hovering.contains(player.getUUID())) {
                level.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.BREEZE_SLIDE,
                        SoundSource.PLAYERS, .35f, 1.25f, false);
            }
            if (player.tickCount % 3 != 0) continue;
            // Capture horizontal facing now; existing puffs retain their own world-space motion.
            Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
            Vec3 side = new Vec3(-forward.z, 0, forward.x);
            // Sample a compact elliptical cloud footprint rather than fixed foot positions.
            for (int puff = 0; puff < 5; puff++) {
                double angle = level.random.nextDouble() * Math.PI * 2;
                double spread = Math.sqrt(level.random.nextDouble());
                Vec3 point = player.position().add(side.scale(Math.cos(angle) * spread * .38))
                        .add(forward.scale(Math.sin(angle) * spread * .28))
                        .add(0, -.10 + level.random.nextDouble() * .10, 0);
                double drift = .006 + level.random.nextDouble() * .006;
                level.addParticle(NimbusParticles.HOVER_CLOUD.get(), point.x, point.y, point.z,
                        -forward.x * drift, -.0005, -forward.z * drift);
            }
        }
        hovering = active;
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) { hovering.clear(); level = null; }
    }
}
