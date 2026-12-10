package net.sonflowers.jeecore.gene.terragolem.server;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.gene.terragolem.network.TerraArmorShockwavePayload;

public final class TerraArmorExcavation {
    private static final int MAX_ADJACENT_BLOCKS = 3;
    private static final Set<UUID> EXCAVATING = new HashSet<>();

    private TerraArmorExcavation() {}

    public static void onBlockBroken(ServerPlayer player, BlockPos origin, ItemStack tool) {
        UUID id = player.getUUID();
        if (EXCAVATING.contains(id) || !TerraArmorManager.isActive(player)
                || !stillUsingTool(player, tool) || player.getRandom().nextFloat() >= 0.4f) return;

        var level = player.serverLevel();
        int broken = 0;
        SoundType firstBreakSound = null;
        EXCAVATING.add(id);
        try {
            for (Direction side : Util.shuffledCopy(Direction.values(), player.getRandom())) {
                if (broken >= MAX_ADJACENT_BLOCKS || !stillUsingTool(player, tool)
                        || player.serverLevel() != level || !TerraArmorManager.isActive(player)) break;
                BlockPos neighbor = origin.relative(side);
                if (!level.isInWorldBounds(neighbor) || !level.hasChunkAt(neighbor)
                        || !level.getWorldBorder().isWithinBounds(neighbor) || !level.mayInteract(player, neighbor)) continue;
                var state = level.getBlockState(neighbor);
                if (state.isAir() || state.liquid() || state.getDestroySpeed(level, neighbor) < 0
                        || (!player.isCreative() && !state.canHarvestBlock(level, neighbor, player))) continue;
                SoundType materialSound = broken == 0 ? state.getSoundType(level, neighbor, player) : firstBreakSound;
                if (player.gameMode.destroyBlock(neighbor) && level.getBlockState(neighbor) != state) {
                    firstBreakSound = materialSound;
                    broken++;
                }
            }
        } finally {
            EXCAVATING.remove(id);
        }
        if (firstBreakSound == null || player.serverLevel() != level) return;

        level.playSound(null, origin, firstBreakSound.getBreakSound(), SoundSource.BLOCKS,
                Math.min(1.2f, firstBreakSound.getVolume()), firstBreakSound.getPitch() * 0.9f);
        level.playSound(null, origin, SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.BLOCKS, 0.48f, 0.88f);
        level.playSound(null, origin, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.BLOCKS, 0.42f, 1.3f);
        Vec3 center = Vec3.atCenterOf(origin);
        Vec3 towardPlayer = player.getEyePosition().lerp(player.position(), 0.28).subtract(center);
        Vec3 direction = towardPlayer.lengthSqr() > 0.01 ? towardPlayer.normalize() : player.getLookAngle().reverse();
        PacketDistributor.sendToPlayersNear(level, null, center.x, center.y, center.z, 48,
                new TerraArmorShockwavePayload(center, direction, (float) towardPlayer.length(), 2.3f, true));
    }

    private static boolean stillUsingTool(ServerPlayer player, ItemStack tool) {
        ItemStack held = player.getMainHandItem();
        return tool == ItemStack.EMPTY ? held.isEmpty() : held == tool && !held.isEmpty();
    }
}
