package net.sonflowers.jeecore.gene.terragolem.server;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemMalfunctionPayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemRepairHudPayload;

/** Runs one timed repair attempt per sneak press. */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class TerragolemRepairManager {
    private static final int CHARGE_TICKS = 24;
    private static final int FOLLOW_UP_CHARGE_TICKS = 36;
    private static final int RELEASE_TICKS = 8;
    private static final int REJUVENATION_TICKS = 6;
    private static final int FOLLOW_UP_RESET_TICKS = 40;
    private static final int INTERRUPTION_LOCK_TICKS = 40;
    private static final float BASE_HEAL = 2.0F;
    private static final float RELEASE_HEAL = 1.0F;
    private static final int HUNGER_COST = 1;
    private static final float SATURATION_COST = 1.0F;
    private static final Map<ServerPlayer, Repair> REPAIRS = new WeakHashMap<>();

    private static final class Repair {
        boolean wasSneaking;
        boolean releaseWindowOpen;
        boolean paused;
        int hudPhase;
        int elapsedTicks = -1;
        long blockedUntil;
        long damageHudUntil;
        long followUpUntil;
        long resultUntil;
        int chargeTicks;

        Repair(boolean wasSneaking) {
            this.wasSneaking = wasSneaking;
        }
    }

    private TerragolemRepairManager() {}

    public static boolean allowsNaturalRegeneration(Player player) {
        return GeneHelper.getPlayerGene(player) != Gene.TERRAGOLEM;
    }

    @SubscribeEvent
    public static void tickSneakHealing(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (allowsNaturalRegeneration(player) || !player.isAlive() || player.isSpectator()) {
            Repair repair = REPAIRS.remove(player);
            if (repair != null) syncIdle(player, repair, TerragolemRepairHudPayload.HIDDEN);
            return;
        }

        boolean sneaking = player.isShiftKeyDown();
        Repair repair = REPAIRS.computeIfAbsent(player, ignored -> new Repair(false));
        boolean pressed = sneaking && !repair.wasSneaking;
        repair.wasSneaking = sneaking;
        long now = player.serverLevel().getGameTime();
        boolean canPayForRepair = canPayForRepair(player);

        if (repair.elapsedTicks < 0) {
            if (now < repair.blockedUntil) {
                syncLockout(player, repair, now);
                return;
            }
            boolean ready = canPayForRepair && hasFooting(player)
                    && !TerragolemReadyUpManager.isReadyUp(player.getUUID())
                    && !TerragolemReadyUpManager.isHeld(player.getUUID());
            if (ready && pressed) {
                repair.elapsedTicks = 0;
                repair.chargeTicks = now < repair.followUpUntil ? FOLLOW_UP_CHARGE_TICKS : CHARGE_TICKS;
                syncActive(player, repair);
            } else if (now >= repair.resultUntil) {
                syncIdle(player, repair, TerragolemRepairHudPayload.HIDDEN);
            }
            return;
        }

        if (!hasFooting(player)) {
            if (player.isPassenger() || !sneaking) {
                finish(player, repair, TerragolemRepairHudPayload.MISSED);
            } else if (!repair.paused) {
                repair.paused = true;
                syncActive(player, repair);
            }
            return;
        }

        boolean resumed = repair.paused;
        repair.paused = false;
        int elapsed = ++repair.elapsedTicks;
        int releaseDeadline = repair.chargeTicks + RELEASE_TICKS;
        if (!sneaking) {
            boolean success = repair.releaseWindowOpen && elapsed <= releaseDeadline && heal(player, RELEASE_HEAL);
            finish(player, repair, success ? TerragolemRepairHudPayload.SUCCESS : TerragolemRepairHudPayload.MISSED,
                    success ? REJUVENATION_TICKS : 0);
        } else if (elapsed >= releaseDeadline || (!repair.releaseWindowOpen && !canPayForRepair)) {
            finish(player, repair, TerragolemRepairHudPayload.MISSED);
        } else if (elapsed >= repair.chargeTicks && !repair.releaseWindowOpen) {
            if (!heal(player, BASE_HEAL)) {
                finish(player, repair, TerragolemRepairHudPayload.MISSED);
                return;
            }
            spendFood(player);
            playHealingFeedback(player);
            repair.releaseWindowOpen = true;
            if (!player.isHurt()) {
                finish(player, repair, TerragolemRepairHudPayload.SUCCESS);
                return;
            }
            syncActive(player, repair);
            TerragolemSoundManager.play(player, SoundEvents.WOLF_ARMOR_REPAIR, 0.7F, 0.9F);
        } else if (resumed) {
            syncActive(player, repair);
        }
    }

    private static boolean canPayForRepair(Player player) {
        return player.isHurt() && (player.getAbilities().instabuild
                || player.getFoodData().getFoodLevel() >= HUNGER_COST);
    }

    private static boolean hasFooting(ServerPlayer player) {
        if (player.isPassenger()) return false;
        AABB bounds = player.getBoundingBox();
        // Use the same foot probe as vanilla, including while the player is submerged.
        AABB feet = new AABB(bounds.minX, bounds.minY - 1.0e-6, bounds.minZ,
                bounds.maxX, bounds.minY, bounds.maxZ);
        return player.serverLevel().findSupportingBlock(player, feet).isPresent();
    }

    @SubscribeEvent
    public static void interruptOnDamage(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0 || !(event.getEntity() instanceof ServerPlayer player)) return;
        Repair repair = REPAIRS.get(player);
        if (repair != null && repair.elapsedTicks >= 0) interrupt(player, true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void interruptOnBlockPlacement(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) interrupt(player);
    }

    public static void interrupt(Player entity) {
        interrupt(entity, false);
    }

    private static void interrupt(Player entity, boolean damaged) {
        if (!(entity instanceof ServerPlayer player) || allowsNaturalRegeneration(player)) return;
        Repair repair = REPAIRS.computeIfAbsent(player, ignored -> new Repair(player.isShiftKeyDown()));
        long now = player.serverLevel().getGameTime();
        repair.blockedUntil = now + INTERRUPTION_LOCK_TICKS;
        repair.followUpUntil = 0;
        if (repair.elapsedTicks >= 0) {
            if (damaged) repair.damageHudUntil = repair.blockedUntil;
            finish(player, repair, damaged ? TerragolemRepairHudPayload.INTERRUPTED : TerragolemRepairHudPayload.HIDDEN);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) REPAIRS.remove(player);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Repair repair = REPAIRS.get(player);
        if (repair != null) {
            finish(player, repair, TerragolemRepairHudPayload.HIDDEN);
            repair.hudPhase = -1;
            repair.resultUntil = 0;
        }
    }

    private static void finish(ServerPlayer player, Repair repair, int result) {
        finish(player, repair, result, 0);
    }

    private static void finish(ServerPlayer player, Repair repair, int result, int overlayTicks) {
        if (repair.elapsedTicks < 0) return;
        if (repair.releaseWindowOpen && (result == TerragolemRepairHudPayload.SUCCESS
                || result == TerragolemRepairHudPayload.MISSED)) {
            repair.followUpUntil = player.serverLevel().getGameTime() + FOLLOW_UP_RESET_TICKS;
        }
        repair.elapsedTicks = -1;
        repair.releaseWindowOpen = false;
        repair.paused = false;
        if (result == TerragolemRepairHudPayload.INTERRUPTED) {
            syncLockout(player, repair, player.serverLevel().getGameTime());
        } else {
            if (result == TerragolemRepairHudPayload.SUCCESS || result == TerragolemRepairHudPayload.MISSED) {
                repair.resultUntil = player.serverLevel().getGameTime() + TerragolemRepairHudPayload.RESULT_TICKS;
            }
            syncIdle(player, repair, result, overlayTicks);
        }
    }

    private static void syncIdle(ServerPlayer player, Repair repair, int phase) {
        syncIdle(player, repair, phase, 0);
    }

    private static void syncIdle(ServerPlayer player, Repair repair, int phase, int overlayTicks) {
        if (repair.hudPhase == phase) return;
        repair.hudPhase = phase;
        PacketDistributor.sendToPlayer(player, new TerragolemRepairHudPayload(phase, overlayTicks, 0, false));
    }

    private static void syncLockout(ServerPlayer player, Repair repair, long now) {
        if (now >= repair.damageHudUntil) {
            syncIdle(player, repair, TerragolemRepairHudPayload.HIDDEN);
            return;
        }
        if (repair.hudPhase == TerragolemRepairHudPayload.INTERRUPTED) return;
        repair.hudPhase = TerragolemRepairHudPayload.INTERRUPTED;
        int remaining = (int) (repair.damageHudUntil - now);
        PacketDistributor.sendToPlayer(player, new TerragolemRepairHudPayload(
                TerragolemRepairHudPayload.INTERRUPTED, INTERRUPTION_LOCK_TICKS, INTERRUPTION_LOCK_TICKS - remaining, false));
    }

    private static void syncActive(ServerPlayer player, Repair repair) {
        int phase = repair.releaseWindowOpen ? TerragolemRepairHudPayload.RELEASE : TerragolemRepairHudPayload.CHARGING;
        repair.hudPhase = phase;
        int duration = repair.releaseWindowOpen ? RELEASE_TICKS : repair.chargeTicks;
        int elapsed = repair.releaseWindowOpen ? repair.elapsedTicks - repair.chargeTicks : repair.elapsedTicks;
        PacketDistributor.sendToPlayer(player, new TerragolemRepairHudPayload(phase, duration, elapsed, repair.paused));
    }

    private static boolean heal(ServerPlayer player, float amount) {
        float before = player.getHealth();
        float missing = player.getMaxHealth() - before;
        if (missing <= 0) return false;
        player.heal(Math.min(amount, missing));
        return player.getHealth() > before;
    }

    private static void spendFood(ServerPlayer player) {
        if (player.getAbilities().instabuild) return;
        var food = player.getFoodData();
        int hungerLeft = Math.max(0, food.getFoodLevel() - HUNGER_COST);
        float saturationLeft = Math.clamp(food.getSaturationLevel() - SATURATION_COST, 0, hungerLeft);
        food.setFoodLevel(hungerLeft);
        food.setSaturation(saturationLeft);
    }

    private static void playHealingFeedback(ServerPlayer player) {
        var level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR,
                SoundSource.PLAYERS, 0.35F, 1.0F);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new TerragolemMalfunctionPayload(player.getUUID(), -1.0f, 0, TerragolemMalfunctionPayload.REPAIR_BURST));
    }
}
