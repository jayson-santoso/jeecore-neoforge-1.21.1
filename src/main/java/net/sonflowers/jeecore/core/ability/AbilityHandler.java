package net.sonflowers.jeecore.core.ability;

import net.sonflowers.jeecore.gene.dryad.server.DryadElixirManager;
import net.sonflowers.jeecore.gene.dryad.server.DryadPassiveHandler;
import net.sonflowers.jeecore.gene.dryad.server.DryadRootSnareManager;
import net.sonflowers.jeecore.gene.infernal.server.InfernalAerialChargeManager;
import net.sonflowers.jeecore.gene.infernal.server.InfernalChargeManager;
import net.sonflowers.jeecore.gene.infernal.server.InfernalRageManager;
import net.sonflowers.jeecore.gene.infernal.server.InfernalSmokeManager;
import net.sonflowers.jeecore.gene.nimbus.server.NimbusAbilities;
import net.sonflowers.jeecore.gene.terragolem.server.TerraArmorManager;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.network.CooldownStatePayload;
import net.sonflowers.jeecore.core.skilltree.Skills;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Dispatches server-side gene abilities and synchronizes per-player cooldowns in game ticks.
 */
public class AbilityHandler {
    private static final Map<UUID, Long> PRIMARY_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> SECONDARY_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> TERRAGOLEM_PRIMARY_COOLDOWNS = new HashMap<>();
    private static final Map<UUID, Long> TERRAGOLEM_SECONDARY_COOLDOWNS = new HashMap<>();

    private static Map<UUID, Long> cooldowns(Player player, boolean primary) {
        if (GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM) {
            return primary ? TERRAGOLEM_PRIMARY_COOLDOWNS : TERRAGOLEM_SECONDARY_COOLDOWNS;
        }
        return primary ? PRIMARY_COOLDOWNS : SECONDARY_COOLDOWNS;
    }

    public static boolean canUsePrimary(Player player) {
        return getPrimaryCooldownRemaining(player) <= 0;
    }

    public static void setPrimaryCooldown(Player player) {
        cooldowns(player, true).put(player.getUUID(), player.level().getGameTime());
        syncCooldown(player, true);
    }

    /** The full cooldown after the player's skill tree upgrades. */
    private static int maxCooldown(Player player, boolean primary) {
        Gene gene = GeneHelper.getPlayerGene(player);
        return primary ? Skills.cooldown(player, gene.getPrimaryCooldown(), "primary")
                : Skills.cooldown(player, gene.getSecondaryCooldown(), "secondary");
    }

    public static int getPrimaryCooldownRemaining(Player player) {
        long current = player.level().getGameTime();
        int max = maxCooldown(player, true);
        long lastUse = cooldowns(player, true).getOrDefault(player.getUUID(), -(long) max);
        return (int) Math.clamp(max - (current - lastUse), 0, max);
    }

    public static boolean canUseSecondary(Player player) {
        return getSecondaryCooldownRemaining(player) <= 0;
    }

    public static void setSecondaryCooldown(Player player) {
        cooldowns(player, false).put(player.getUUID(), player.level().getGameTime());
        syncCooldown(player, false);
    }

    public static int getSecondaryCooldownRemaining(Player player) {
        long current = player.level().getGameTime();
        int max = maxCooldown(player, false);
        long lastUse = cooldowns(player, false).getOrDefault(player.getUUID(), -(long) max);
        return (int) Math.clamp(max - (current - lastUse), 0, max);
    }

    public static void usePrimaryAbility(Player player) {
        // Rage pounces use their own charge budget rather than smokeform's cooldown.
        if (GeneHelper.getPlayerGene(player) == Gene.INFERNAL && InfernalAerialChargeManager.activateOrDive(player)) return;
        if (!canUsePrimary(player)) return;

        Gene gene = GeneHelper.getPlayerGene(player);
        if (gene == Gene.DRYAD && DryadPassiveHandler.isAbilityBlocked(player)) return;

        switch (gene) {
            case NIMBUS -> NimbusAbilities.dash(player);
            case INFERNAL -> InfernalSmokeManager.toggleSmokeForm(player);
            case DRYAD -> DryadElixirManager.throwElixir(player);
            default -> {}
        }
    }

    public static void useSecondaryAbility(Player player) {
        Gene gene = GeneHelper.getPlayerGene(player);
        if (Skills.blocksSecondary(player)) return;
        if (!canUseSecondary(player)) return;

        if (gene == Gene.DRYAD && DryadPassiveHandler.isAbilityBlocked(player)) return;

        switch (gene) {
            case NIMBUS -> {
                if (player instanceof ServerPlayer serverPlayer) net.sonflowers.jeecore.gene.nimbus.server.NimbusGustManager.start(serverPlayer);
            }
            case INFERNAL -> InfernalChargeManager.flick(player);
            case DRYAD -> DryadRootSnareManager.activate(player);
            default -> {}
        }
    }

    public static void useAlternativeAbility(Player player) {
        if (player.isAlive() && !player.isSpectator() && GeneHelper.getPlayerGene(player) == Gene.INFERNAL
                && !InfernalRageManager.isRaging(player)) {
            InfernalRageManager.activate(player);
        }
    }

    private static void syncCooldown(Player player, boolean primary) {
        int maxTicks = maxCooldown(player, primary);
        int remainingTicks = primary ? getPrimaryCooldownRemaining(player) : getSecondaryCooldownRemaining(player);
        if (player instanceof ServerPlayer serverPlayer) {
            int slot = primary ? CooldownStatePayload.PRIMARY : CooldownStatePayload.SECONDARY;
            PacketDistributor.sendToPlayer(serverPlayer, new CooldownStatePayload(slot, remainingTicks, maxTicks));
        }
    }

    public static void syncCooldowns(Player player) {
        syncCooldown(player, true);
        syncCooldown(player, false);
        if (player instanceof ServerPlayer serverPlayer && GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM) {
            PacketDistributor.sendToPlayer(serverPlayer, new CooldownStatePayload(CooldownStatePayload.ALTERNATIVE,
                    TerraArmorManager.getCooldownRemaining(player),
                    Skills.cooldown(player, TerraArmorManager.COOLDOWN_TICKS, "special")));
        }
    }

    /** Clears ability cooldown state regardless of the player's currently selected gene. */
    public static void clearCooldowns(ServerPlayer player) {
        UUID uuid = player.getUUID();
        PRIMARY_COOLDOWNS.remove(uuid);
        SECONDARY_COOLDOWNS.remove(uuid);
        TERRAGOLEM_PRIMARY_COOLDOWNS.remove(uuid);
        TERRAGOLEM_SECONDARY_COOLDOWNS.remove(uuid);
        TerraArmorManager.clearCooldown(player);

        var data = player.getData(net.sonflowers.jeecore.core.gene.GeneDataAttachment.PLAYER_GENE_DATA);
        data.setSmokeCooldownTicks(0);
        data.setIgnitionCooldownTicks(0);

        if (GeneHelper.getPlayerGene(player) == Gene.INFERNAL) {
            net.sonflowers.jeecore.gene.infernal.server.InfernalSmokeManager.sync(player);
            net.sonflowers.jeecore.gene.infernal.server.InfernalChargeManager.sync(player);
        }
        syncCooldowns(player);
    }
}
