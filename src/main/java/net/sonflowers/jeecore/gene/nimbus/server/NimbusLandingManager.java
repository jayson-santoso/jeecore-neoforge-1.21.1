package net.sonflowers.jeecore.gene.nimbus.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.nimbus.NimbusLandingAnimation;
import net.sonflowers.jeecore.gene.nimbus.NimbusLandingTrace;
import net.sonflowers.jeecore.gene.nimbus.network.NimbusLandingPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Detects one grounded landing while preserving Nimbus's existing fall immunity. */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class NimbusLandingManager {
    private static final Map<UUID, Trace> TRACES = new HashMap<>();
    private static final class Trace {
        final Level level;
        final int entityId;
        final NimbusLandingTrace motion = new NimbusLandingTrace();
        Vec3 previous;
        Trace(ServerPlayer player) {
            level = player.level(); entityId = player.getId(); previous = player.position();
            motion.sample(player.getY(), player.onGround(), true);
        }
    }
    private NimbusLandingManager() {}
    /** Vanilla plays impact sounds before damage cancellation; stop that fall path for Nimbus. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void silenceFall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && GeneHelper.getPlayerGene(player) == Gene.NIMBUS)
            event.setCanceled(true);
    }
    private static boolean eligible(Player player) {
        return player.isAlive() && !player.isSpectator() && GeneHelper.getPlayerGene(player) == Gene.NIMBUS;
    }
    private static Trace trace(ServerPlayer player) {
        Trace trace = TRACES.get(player.getUUID());
        if (trace == null || trace.level != player.level() || trace.entityId != player.getId()
                || trace.previous.distanceToSqr(player.position()) > 256) {
            trace = new Trace(player);
            TRACES.put(player.getUUID(), trace);
        }
        return trace;
    }
    public static void beginDash(Player player) {
        if (player instanceof ServerPlayer sp && eligible(sp)) trace(sp).motion.beginDash();
    }
    public static void dashEnded(Player player) {
        if (!(player instanceof ServerPlayer sp)) return;
        if (!eligible(sp)) { TRACES.remove(sp.getUUID()); return; }
        Trace trace = trace(sp);
        // A prior touchdown may already have emitted the dash poof before its minimum timer ended.
        if (trace.motion.finishDash() && groundLanding(sp)) {
            // Dash ends in the pre-tick hook. Consume this contact before the post-tick fall check.
            var landing = trace.motion.sample(sp.getY(), true, false);
            trace.previous = sp.position();
            emit(sp, landing == null ? 0 : landing.distance());
        }
    }
    private static boolean groundLanding(Player player) {
        return player.onGround() && !player.isInWaterOrBubble() && !player.isInLava()
                && !player.isPassenger() && !player.getAbilities().flying && !player.isFallFlying();
    }
    @SubscribeEvent public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!eligible(player)) { TRACES.remove(player.getUUID()); return; }
        Trace trace = trace(player);
        boolean interrupted = player.isInWaterOrBubble() || player.isInLava() || player.isPassenger()
                || player.getAbilities().flying || player.isFallFlying() || player.onClimbable();
        if (interrupted) trace.motion.finishDash();
        boolean resetFall = interrupted || player.isCreative() || player.hasEffect(MobEffects.SLOW_FALLING)
                || player.hasEffect(MobEffects.LEVITATION);
        var landing = trace.motion.sample(player.getY(), player.onGround(), resetFall);
        trace.previous = player.position();
        if (landing == null || !groundLanding(player)) return;
        boolean hazardous = !resetFall && player.level().getGameRules().getBoolean(GameRules.RULE_FALL_DAMAGE)
                && !player.getType().is(EntityTypeTags.FALL_DAMAGE_IMMUNE)
                && !(player.level().getBlockState(player.getOnPos()).is(Blocks.SLIME_BLOCK)
                && !player.isSuppressingBounce())
                && NimbusLandingAnimation.shouldPlayFallPoof(landing.distance(),
                player.getAttributeValue(Attributes.SAFE_FALL_DISTANCE),
                player.getAttributeValue(Attributes.FALL_DAMAGE_MULTIPLIER));
        if (landing.dash() || hazardous) emit(player, landing.distance());
    }
    private static void emit(ServerPlayer player, double distance) {
        var random = player.getRandom();
        int variant = random.nextBoolean() ? 1 : 0;
        float yaw = random.nextFloat() * (float)(Math.PI * 2);
        float spin = (random.nextBoolean() ? 1 : -1) * (.12f + random.nextFloat() * .12f);
        float size = 1.90f + (float)Math.min(distance, 12) * .05f;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new NimbusLandingPayload(player.getUUID(),
                player.position().add(0, .025, 0), variant, yaw, size, spin));
        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SHULKER_BULLET_HURT, SoundSource.PLAYERS,
                NimbusLandingAnimation.soundVolume(distance), NimbusLandingAnimation.soundPitch(distance));
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { TRACES.remove(e.getEntity().getUUID()); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e) { TRACES.remove(e.getEntity().getUUID()); }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { TRACES.remove(e.getEntity().getUUID()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) { TRACES.clear(); }
}
