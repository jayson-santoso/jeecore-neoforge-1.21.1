package net.sonflowers.jeecore.gene.dryad.server;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.DryadFruitParticles;
import net.sonflowers.jeecore.core.ability.AbilityHandler;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.registry.ModEntities;
import net.sonflowers.jeecore.gene.dryad.DryadFruitFlight;
import net.sonflowers.jeecore.gene.dryad.entity.DryadFruitCubeEntity;
import net.sonflowers.jeecore.gene.dryad.network.DryadThrowPayload;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Runs server elixir throws and ticks their gameplay alongside root snare updates.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public class DryadElixirManager {
    private static final int AURA_DURATION_TICKS = 200;
    private static final int HEAL_INTERVAL_TICKS = 5;
    private static final float HEAL_AMOUNT = 1.0f;
    private static final double AURA_RADIUS = 3.5;
    private static final double AURA_RADIUS_SQR = AURA_RADIUS * AURA_RADIUS;
    private static final List<AuraZone> ACTIVE_AURAS = new ArrayList<>();
    private static final Map<UUID, PendingThrow> PENDING_THROWS = new HashMap<>();

    public static void throwElixir(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (PENDING_THROWS.containsKey(player.getUUID())) return;
        if (!canThrow(serverPlayer)) {
            syncThrow(serverPlayer, DryadThrowPayload.IDLE);
            return;
        }

        ServerLevel level = serverPlayer.serverLevel();
        PENDING_THROWS.put(player.getUUID(), new PendingThrow(serverPlayer, level,
                DryadFruitFlight.launch(player, 1), level.getGameTime() + DryadFruitFlight.WINDUP_TICKS));
        syncThrow(serverPlayer, DryadThrowPayload.THROW);
    }

    public static void handleThrowInput(ServerPlayer player, int phase) {
        if (phase == DryadThrowPayload.THROW) {
            throwElixir(player);
        } else if (!PENDING_THROWS.containsKey(player.getUUID())) {
            if (phase == DryadThrowPayload.IDLE || phase == DryadThrowPayload.READY && canThrow(player)) {
                syncThrow(player, phase);
            }
        }
    }

    private static boolean canThrow(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && GeneHelper.getPlayerGene(player) == Gene.DRYAD
                && !DryadPassiveHandler.isAbilityBlocked(player) && AbilityHandler.canUsePrimary(player);
    }

    private static void syncThrow(ServerPlayer player, int phase) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new DryadThrowPayload(phase, player.getId()));
    }

    private static void launch(PendingThrow pending) {
        ServerPlayer player = pending.player();
        ServerLevel level = pending.level();
        DryadFruitCubeEntity fruit = new DryadFruitCubeEntity(ModEntities.DRYAD_FRUIT_CUBE.get(), level);
        fruit.launch(player.getId(), pending.launch());
        if (!level.addFreshEntity(fruit)) {
            syncThrow(player, DryadThrowPayload.IDLE);
            return;
        }

        syncThrow(player, DryadThrowPayload.RELEASE);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.7f, 2.0f);
        AbilityHandler.setPrimaryCooldown(player);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        Iterator<PendingThrow> throwsInProgress = PENDING_THROWS.values().iterator();
        while (throwsInProgress.hasNext()) {
            PendingThrow pending = throwsInProgress.next();
            ServerPlayer player = pending.player();
            if (player.isRemoved() || player.hasDisconnected()) {
                throwsInProgress.remove();
            } else if (player.serverLevel() != pending.level() || !canThrow(player)) {
                throwsInProgress.remove();
                syncThrow(player, DryadThrowPayload.IDLE);
            } else if (pending.level().getGameTime() >= pending.releaseTick()) {
                throwsInProgress.remove();
                launch(pending);
            }
        }
        // Tick root snare for all server levels.
        for (ServerLevel level : event.getServer().getAllLevels()) {
            DryadRootSnareManager.tick(level);
            tickAuras(level);
        }
    }

    private static void tickAuras(ServerLevel level) {
        long gameTime = level.getGameTime();

        Iterator<AuraZone> iterator = ACTIVE_AURAS.iterator();
        while (iterator.hasNext()) {
            AuraZone aura = iterator.next();
            if (aura.level != level.dimension()) continue;

            if (gameTime - aura.spawnTime >= AURA_DURATION_TICKS) {
                HealAuraLightManager.release(level, aura.lightPos);
                HealManager.removeZone(aura.pos);
                iterator.remove();
                continue;
            }

            for (ServerPlayer player : level.players()) {
                applyAuraEffects(player, aura, gameTime);
            }
        }
    }

    public static void createAura(ServerLevel level, BlockPos pos) {
        if (ACTIVE_AURAS.removeIf(aura -> {
            if (aura.level != level.dimension() || !aura.pos.equals(pos)) return false;
            HealAuraLightManager.release(level, aura.lightPos);
            return true;
        })) {
            HealManager.removeZone(pos);
        }
        ACTIVE_AURAS.add(new AuraZone(level.dimension(), pos, level.getGameTime(), HealAuraLightManager.acquire(level, pos)));
        HealManager.addZone(pos, level.getGameTime());

        level.sendParticles(DryadFruitParticles.AURA_POOF.get(), pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5,
                12, 0.15, 0.05, 0.15, 0.5);
        level.sendParticles(DryadFruitParticles.AURA_TOTEM.get(), pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5,
                24, 0.2, 0.1, 0.2, 1.0);
        level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.8f, 1.5f);
        level.playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.8f);
    }

    private static void applyAuraEffects(ServerPlayer player, AuraZone aura, long gameTime) {
        Vec3 center = Vec3.atCenterOf(aura.pos);
        double dx = player.getX() - center.x;
        double dz = player.getZ() - center.z;
        if (dx * dx + dz * dz > AURA_RADIUS_SQR || Math.abs(player.getY() - center.y) > 2.5) return;

        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, true, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 15, 0, true, false, true));

        if (gameTime % HEAL_INTERVAL_TICKS == 0) {
            boolean healed = player.getHealth() < player.getMaxHealth();
            if (healed) {
                player.heal(HEAL_AMOUNT);
                player.serverLevel().sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.0, player.getZ(),
                        5, 0.4, 0.5, 0.4, 0.08);
            }
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.WITHER);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ACTIVE_AURAS.clear();
        PENDING_THROWS.clear();
        HealManager.getZones().clear();
    }

    private record AuraZone(ResourceKey<Level> level, BlockPos pos, long spawnTime, BlockPos lightPos) {
    }

    private record PendingThrow(ServerPlayer player, ServerLevel level, DryadFruitFlight.Launch launch, long releaseTick) {}
}
