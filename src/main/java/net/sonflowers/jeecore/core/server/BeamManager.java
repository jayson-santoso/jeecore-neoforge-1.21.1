package net.sonflowers.jeecore.core.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.network.BeamPayload;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks beam state on both logical sides; the server applies beam hits and synchronizes state to
 * clients.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public class BeamManager {
    public static final double HELD_BEAM_RANGE = 30.0;
    private static final double HELD_BEAM_HIT_PADDING = 0.5;
    // Keep timestamps off the client mirror, including in single player.
    private static final Map<UUID, Long> BEAMING_PLAYERS = new ConcurrentHashMap<>();
    private static final Set<UUID> CLIENT_BEAMING_PLAYERS = ConcurrentHashMap.newKeySet();

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Pre event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide() && isBeaming(player)) {
            applyBeamHit(player);
            applyBeamRecoil(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        // Sync all currently beaming players to the newly joined player.
        if (event.getEntity() instanceof ServerPlayer sp) {
            for (UUID uuid : BEAMING_PLAYERS.keySet()) {
                PacketDistributor.sendToPlayer(sp, new BeamPayload(uuid, true));
            }
        }
    }

    private static void applyBeamRecoil(Player player) {
        if (player.isShiftKeyDown()) return;
        Vec3 look = player.getViewVector(1.0F);
        Vec3 recoilDir = look.reverse();
        player.addDeltaMovement(new Vec3(recoilDir.x * 0.035, recoilDir.y * 0.09, recoilDir.z * 0.035));
        player.hurtMarked = true;
        if (recoilDir.y * 0.09 > 0 || player.getDeltaMovement().y > -0.1) {
            player.fallDistance = 0;
        }
    }

    private static void applyBeamHit(Player player) {
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = start.add(look.scale(HELD_BEAM_RANGE));

        long elapsedTicks = getBeamingElapsedTicks(player);

        BlockHitResult blockHit = player.level().clip(
                new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        if (GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM && elapsedTicks % 8 == 0) {
            spawnBlockImpactSmoke(player, blockHit);
        }

        Vec3 blockEnd = blockHit.getLocation();
        AABB area = new AABB(start, blockEnd).inflate(HELD_BEAM_HIT_PADDING);
        float ramp = Math.clamp(elapsedTicks / 40.0F, 0.0F, 1.0F);
        float damage = 2.0F + 3.0F * ramp;
        Vec3 push = look.scale(0.04);
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != player && entity.isAlive() && !entity.isSpectator() && entity.isPickable())) {
            AABB bounds = target.getBoundingBox().inflate(HELD_BEAM_HIT_PADDING);
            if (!bounds.contains(start) && bounds.clip(start, blockEnd).isEmpty()) continue;
            target.addDeltaMovement(push);
            target.hurtMarked = true;
            target.hurt(player.damageSources().playerAttack(player), damage);
        }
    }

    public static void spawnBlockImpactSmoke(Player player, BlockHitResult hit) {
        if (!(player.level() instanceof ServerLevel level) || hit.getType() != HitResult.Type.BLOCK) return;
        // Offset outside the impacted face so the slow smoke is visible rather than buried in the
        // block.
        Vec3 point = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.06));
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, point.x, point.y, point.z,
                4, 0.3, 0.3, 0.3, 0.2);
    }

    public static boolean isBeaming(Player player) {
        return player != null && (player.level().isClientSide
                ? CLIENT_BEAMING_PLAYERS.contains(player.getUUID()) : BEAMING_PLAYERS.containsKey(player.getUUID()));
    }

    public static boolean hasBeamingPlayers() {
        return !CLIENT_BEAMING_PLAYERS.isEmpty();
    }

    /**
     * Server-side: ticks elapsed since the beam started, 0 when not beaming.
     */
    public static long getBeamingElapsedTicks(Player player) {
        Long start = BEAMING_PLAYERS.get(player.getUUID());
        if (start == null) return 0;
        return Math.max(0, player.level().getGameTime() - start);
    }

    public static void setBeaming(Player player, boolean beaming) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        Long startTime = player.level().getGameTime();
        boolean changed = beaming != BEAMING_PLAYERS.containsKey(uuid);
        if (beaming) BEAMING_PLAYERS.put(uuid, startTime);
        else BEAMING_PLAYERS.remove(uuid);
        if (changed) {
            PacketDistributor.sendToPlayersTrackingEntity(player, new BeamPayload(uuid, beaming));
            if (player instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new BeamPayload(uuid, beaming));
            }
        }
    }

    /**
     * Called client-side from BeamPayload handler — does not re-broadcast.
     */
    public static void setBeamingClient(UUID uuid, boolean beaming) {
        if (beaming) CLIENT_BEAMING_PLAYERS.add(uuid);
        else CLIENT_BEAMING_PLAYERS.remove(uuid);
    }

    public static void resetClientBeams() {
        CLIENT_BEAMING_PLAYERS.clear();
    }
}
