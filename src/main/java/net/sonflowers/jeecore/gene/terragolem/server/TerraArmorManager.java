package net.sonflowers.jeecore.gene.terragolem.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.terragolem.TerraArmorAnimation;
import net.sonflowers.jeecore.gene.terragolem.network.TerraArmorStatePayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerraArmorHudPayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerraArmorLowHeatPayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemMalfunctionPayload;

/**
 * Owns TerraArmor's server-authoritative state, growth, defenses, and lifecycle.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class TerraArmorManager {
    public static final int TRANSITION_TICKS = TerraArmorAnimation.DURATION_TICKS;
    public static final float GROWTH = 1.3f;
    public static final int COOLDOWN_TICKS = 1200;
    private static final int MAX_MANUAL_COOLDOWN_REFUND_TICKS = 600;
    private static final int MAX_ACTIVE_TICKS = 1200;
    private static final float HEAT_PER_HEALTH_POINT = 20.0f;
    private static final int DEPLETED_SHIELD_GRACE_TICKS = 100;
    public static final float MINIMUM_HEAT = 20.0f;
    private static final ResourceLocation SCALE_MODIFIER = id("terra-armor_scale");
    private static final ResourceLocation ENTITY_REACH_MODIFIER = id("terra-armor_entity_reach");
    private static final ResourceLocation BLOCK_REACH_MODIFIER = id("terra-armor_block_reach");
    private static final ResourceLocation ARMOR_MODIFIER = id("terra-armor_armor");
    private static final ResourceLocation SPEED_MODIFIER = id("terra-armor_speed");
    private static final ResourceLocation MINING_SPEED_MODIFIER = id("terra-armor_mining_speed");
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final Map<UUID, Long> GRACE_ENDS = new HashMap<>();

    private static final class State {
        final ServerPlayer player;
        final ServerLevel level;
        final long started;
        final boolean forming;
        final float from;
        final long assemblyStarted;
        long nextGraceSmoke;
        float absorption;
        State(ServerPlayer player, boolean forming, float from, long assemblyStarted) {
            this.player = player;
            this.level = player.serverLevel();
            this.started = level.getGameTime();
            this.forming = forming;
            this.from = from;
            this.assemblyStarted = forming ? started : assemblyStarted;
        }
        float progress() {
            int duration = forming ? TRANSITION_TICKS : net.sonflowers.jeecore.gene.terragolem.TerraArmorAnimation.DROP_TICKS;
            float t = Mth.clamp((level.getGameTime() - started) / (float) duration, 0, 1);
            t = t * t * (3 - 2 * t);
            return Mth.lerp(t, from, forming ? 1 : 0);
        }
        TerraArmorStatePayload payload() {
            return new TerraArmorStatePayload(player.getUUID(), started, forming, from, assemblyStarted);
        }
    }

    private TerraArmorManager() {}

    public static void toggle(ServerPlayer player) {
        if (isActive(player)) deactivate(player);
        else activate(player);
    }

    public static int activate(ServerPlayer player) {
        if (GeneHelper.getPlayerGene(player) != Gene.TERRAGOLEM) return 0;
        if (STATES.containsKey(player.getUUID()) || getCooldownRemaining(player) > 0) return 0;
        if (!player.isAlive() || player.isSpectator() || player.isPassenger()
                || player.isSwimming() || player.isFallFlying() || player.isSleeping()
                || TerragolemOverheatManager.isPrimaryLocked(player.getUUID())
                || TerragolemReadyUpManager.isReadyUp(player.getUUID())
                || TerragolemReadyUpManager.isHeld(player.getUUID())
                || TerragolemReadyUpManager.isInBigStun(player.getUUID())
                || TerragolemReadyUpManager.isInAftermath(player.getUUID())) return temporarilyBlocked(player);
        float heat = TerragolemOverheatManager.getHeat(player.getUUID());
        if (heat < MINIMUM_HEAT) {
            PacketDistributor.sendToPlayer(player, new TerraArmorLowHeatPayload());
            return activationFail(player, "Not enough heat");
        }
        if (!TerraArmorSpace.makeRoom(player, standingBox(player, GROWTH)))
            return temporarilyBlocked(player);
        State state = new State(player, true, 0, 0);
        state.absorption = heat / HEAT_PER_HEALTH_POINT;
        STATES.put(player.getUUID(), state);
        GRACE_ENDS.remove(player.getUUID());
        TerragolemOverheatManager.drainForTerraArmor(player);
        applyShellModifiers(player, 0);
        TerragolemPassiveHandler.applyPassiveAttributes(player);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.DEEPSLATE_BREAK,
                SoundSource.PLAYERS, 0.85f, 0.6f);
        broadcast(state.payload(), player);
        syncHud(player, TerraArmorHudPayload.ACTIVE, 0, state.absorption, heat);
        net.sonflowers.jeecore.core.ability.AbilityHandler.syncCooldowns(player);
        net.sonflowers.jeecore.gene.terragolem.server.TerraArmorTargetManager.refresh(player);
        return 1;
    }

    public static int deactivate(ServerPlayer player) {
        State old = STATES.get(player.getUUID());
        if (old == null) { removeModifiers(player); return fail(player, "TerraArmor is not active."); }
        if (!old.forming) return 0;
        float remainingHeat = Mth.clamp(old.absorption * HEAT_PER_HEALTH_POINT
                / TerragolemOverheatManager.MAX_OVERHEAT, 0, 1);
        int refund = Math.round(remainingHeat * MAX_MANUAL_COOLDOWN_REFUND_TICKS);
        beginEnding(player, old, COOLDOWN_TICKS - refund);
        return 1;
    }

    public static boolean isActive(Player player) {
        State state = STATES.get(player.getUUID());
        return state != null && state.forming;
    }

    public static boolean isAtFullSize(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        return state != null && state.forming && state.progress() >= 0.98f;
    }

    public static int getCooldownRemaining(Player player) {
        long until = player.getData(net.sonflowers.jeecore.core.gene.GeneDataAttachment.PLAYER_GENE_DATA)
                .getTerraArmorCooldownUntil();
        return (int) Mth.clamp(until - overworldTime(player), 0, COOLDOWN_TICKS);
    }

    public static void clearCooldown(Player player) {
        setCooldownDeadline(player, 0);
    }

    public static boolean canGainHeat(Player player) { return !isActive(player); }

    public static boolean isInGrace(Player player) {
        return GRACE_ENDS.containsKey(player.getUUID());
    }

    public static float absorbDamage(ServerPlayer player, float damage) {
        State state = STATES.get(player.getUUID());
        if (state == null || !state.forming || state.absorption <= 0 || !Float.isFinite(damage) || damage <= 0
                || state.level != player.serverLevel()) return 0;
        long now = state.level.getGameTime();
        if (now >= state.started + MAX_ACTIVE_TICKS) return 0;
        float absorbed = Math.min(damage, state.absorption);
        state.absorption -= absorbed;
        TerragolemOverheatManager.playAbsorptionFeedback(player);
        TerraArmorCombatHandler.markHeatBlockedKnockback(player);
        if (state.absorption > 0) {
            syncHud(player, TerraArmorHudPayload.ACTIVE, 0, state.absorption, 0);
        } else {
            long end = Math.min(now + DEPLETED_SHIELD_GRACE_TICKS, state.started + MAX_ACTIVE_TICKS);
            GRACE_ENDS.put(player.getUUID(), end);
            state.nextGraceSmoke = now + 5 + player.getRandom().nextInt(9);
            player.serverLevel().playSound(null, player.blockPosition(),
                    SoundEvents.WITHER_BREAK_BLOCK, SoundSource.BLOCKS, 1.2f, 1.6f);
            syncHud(player, TerraArmorHudPayload.GRACE, (int) (end - now));
        }
        return absorbed;
    }

    private static long overworldTime(Player player) {
        return player.getServer() == null ? player.level().getGameTime() : player.getServer().overworld().getGameTime();
    }

    private static void setCooldownDeadline(Player player, long deadline) {
        player.getData(net.sonflowers.jeecore.core.gene.GeneDataAttachment.PLAYER_GENE_DATA)
                .setTerraArmorCooldownUntil(deadline);
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        State state = STATES.get(player.getUUID());
        if (state == null) return;
        if (!player.isAlive() || player.serverLevel() != state.level || player.isSpectator()
                || player.isPassenger() || player.isSwimming() || player.isFallFlying() || player.isSleeping()
                || GeneHelper.getPlayerGene(player) != Gene.TERRAGOLEM
                || TerragolemOverheatManager.isPrimaryLocked(player.getUUID())) { clear(player); return; }
        float progress = state.progress();
        double factor = 1 + (GROWTH - 1) * progress;
        if (state.forming && state.level.getGameTime() - state.started <= TRANSITION_TICKS
                && !TerraArmorSpace.makeRoom(player, standingBox(player, factor))) {
            temporarilyBlocked(player);
            clear(player);
            return;
        }
        if (state.forming) {
            long now = state.level.getGameTime();
            Long graceEnd = GRACE_ENDS.get(player.getUUID());
            long end = graceEnd == null ? state.started + MAX_ACTIVE_TICKS : graceEnd;
            if (now >= end) { beginEnding(player, state, COOLDOWN_TICKS); return; }
            if (graceEnd != null && now >= state.nextGraceSmoke) {
                state.nextGraceSmoke = now + 11 + player.getRandom().nextInt(15);
                PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new TerragolemMalfunctionPayload(
                        player.getUUID(), -1.0f, 0, TerragolemMalfunctionPayload.ARMOR_GRACE_SMOKE));
            }
        }
        if (!state.forming && progress <= 0) { clear(player); return; }
        if (state.forming && state.level.getGameTime() - state.started >= TerraArmorAnimation.MASK_END_TICKS
                && player.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(SPEED_MODIFIER)) {
            remove(player, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.NETHERITE_BLOCK_PLACE,
                    SoundSource.PLAYERS, 0.8f, 0.85f);
        }
        applyScaleReach(player, factor);
        if (state.forming) net.sonflowers.jeecore.gene.terragolem.server.TerraArmorTargetManager.tick(player);
    }

    private static AABB standingBox(ServerPlayer player, double shellFactor) {
        var scale = player.getAttribute(Attributes.SCALE);
        var owned = scale.getModifier(SCALE_MODIFIER);
        double currentShellFactor = owned == null ? 1 : 1 + owned.amount();
        var standing = player.getDimensions(Pose.STANDING);
        double ratio = shellFactor / currentShellFactor;
        double halfWidth = standing.width() * ratio / 2;
        return new AABB(player.getX() - halfWidth, player.getY(), player.getZ() - halfWidth,
                player.getX() + halfWidth, player.getY() + standing.height() * ratio, player.getZ() + halfWidth).deflate(0.0001);
    }

    private static void removeModifiers(ServerPlayer player) {
        remove(player, Attributes.SCALE, SCALE_MODIFIER);
        remove(player, Attributes.ENTITY_INTERACTION_RANGE, ENTITY_REACH_MODIFIER);
        remove(player, Attributes.BLOCK_INTERACTION_RANGE, BLOCK_REACH_MODIFIER);
        removeShellBenefits(player);
        player.refreshDimensions();
    }

    private static void clear(ServerPlayer player) {
        State state = STATES.remove(player.getUUID());
        if (state != null && state.forming) startCooldown(player);
        GRACE_ENDS.remove(player.getUUID());
        if (state != null) broadcast(new TerraArmorStatePayload(player.getUUID(), state.level.getGameTime(), false, 0, state.assemblyStarted), player);
        removeModifiers(player);
        TerraArmorTargetManager.clear(player);
        syncHud(player, TerraArmorHudPayload.INACTIVE, 0);
    }

    private static void beginEnding(ServerPlayer player, State old, int cooldownTicks) {
        State state = new State(player, false, old.progress(), old.assemblyStarted);
        STATES.put(player.getUUID(), state);
        startCooldown(player, cooldownTicks);
        GRACE_ENDS.remove(player.getUUID());
        broadcast(state.payload(), player);
        removeShellBenefits(player);
        TerragolemPassiveHandler.applyPassiveAttributes(player);
        TerraArmorTargetManager.clear(player);
        syncHud(player, TerraArmorHudPayload.INACTIVE, 0);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.MUD_BRICKS_BREAK, SoundSource.PLAYERS, 0.35f, 0.75f);
        TerragolemOverheatManager.markActivity(player);
    }

    private static void removeShellBenefits(ServerPlayer player) {
        remove(player, Attributes.ARMOR, ARMOR_MODIFIER);
        remove(player, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER);
        remove(player, Attributes.BLOCK_BREAK_SPEED, MINING_SPEED_MODIFIER);
    }

    private static void applyShellModifiers(ServerPlayer player, double progress) {
        replace(player, Attributes.ARMOR, ARMOR_MODIFIER, 6.0, AttributeModifier.Operation.ADD_VALUE);
        replace(player, Attributes.MOVEMENT_SPEED, SPEED_MODIFIER, -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        replace(player, Attributes.BLOCK_BREAK_SPEED, MINING_SPEED_MODIFIER, 0.6,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        applyScaleReach(player, 1 + (GROWTH - 1) * progress);
    }

    private static void startCooldown(ServerPlayer player) {
        startCooldown(player, COOLDOWN_TICKS);
    }

    private static void startCooldown(ServerPlayer player, int cooldownTicks) {
        setCooldownDeadline(player, overworldTime(player)
                + net.sonflowers.jeecore.core.skilltree.Skills.cooldown(player, cooldownTicks, "special"));
        net.sonflowers.jeecore.core.ability.AbilityHandler.syncCooldowns(player);
    }

    private static void applyScaleReach(ServerPlayer player, double factor) {
        replace(player, Attributes.SCALE, SCALE_MODIFIER, factor - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        replace(player, Attributes.ENTITY_INTERACTION_RANGE, ENTITY_REACH_MODIFIER, factor - 1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        replace(player, Attributes.BLOCK_INTERACTION_RANGE, BLOCK_REACH_MODIFIER, factor - 1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        player.refreshDimensions();
    }

    private static void replace(Player player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                ResourceLocation id, double value, AttributeModifier.Operation operation) {
        var instance = player.getAttribute(attribute);
        if (instance == null) return;
        var current = instance.getModifier(id);
        if (current != null && Math.abs(current.amount() - value) < 0.00001) return;
        instance.removeModifier(id);
        if (Math.abs(value) > 0.00001) instance.addTransientModifier(new AttributeModifier(id, value, operation));
    }

    private static void remove(Player player, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                               ResourceLocation id) {
        var instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(id);
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, path); }

    private static void syncHud(ServerPlayer player, int phase, int ticks) {
        syncHud(player, phase, ticks, 0, 0);
    }

    private static void syncHud(ServerPlayer player, int phase, int ticks, float absorption, float convertedHeat) {
        PacketDistributor.sendToPlayer(player, new TerraArmorHudPayload(phase, ticks, absorption, convertedHeat));
    }

    private static void broadcast(TerraArmorStatePayload payload, ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, payload);
    }

    private static int fail(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), false);
        return 0;
    }

    private static int temporarilyBlocked(ServerPlayer player) {
        return activationFail(player, "Cannot activate at this moment");
    }

    private static int activationFail(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.RED), true);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASS.value(),
                SoundSource.PLAYERS, 0.9f, 0.7f);
        return 0;
    }

    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer target) {
            State state = STATES.get(target.getUUID());
            if (state != null) PacketDistributor.sendToPlayer(observer, state.payload());
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer player) {
            boolean shellWasActive = STATES.containsKey(player.getUUID());
            clear(player);
            if (shellWasActive && event.getEntity() instanceof ServerPlayer replacement) {
                long deadline = player.getData(net.sonflowers.jeecore.core.gene.GeneDataAttachment.PLAYER_GENE_DATA)
                        .getTerraArmorCooldownUntil();
                setCooldownDeadline(replacement, deadline);
                net.sonflowers.jeecore.core.ability.AbilityHandler.syncCooldowns(replacement);
            }
        }
        if (event.getEntity() instanceof ServerPlayer player) removeModifiers(player);
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        for (State state : java.util.List.copyOf(STATES.values())) if (state.level == event.getLevel()) clear(state.player);
    }
    @SubscribeEvent public static void stop(ServerStoppedEvent event) {
        for (State state : java.util.List.copyOf(STATES.values())) {
            if (state.forming) startCooldown(state.player);
            removeModifiers(state.player);
        }
        STATES.clear();
    }
}
