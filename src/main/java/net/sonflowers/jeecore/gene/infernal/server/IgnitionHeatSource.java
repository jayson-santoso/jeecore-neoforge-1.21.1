package net.sonflowers.jeecore.gene.infernal.server;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Finds and consumes one nearby source of heat on the server. */
record IgnitionHeatSource(BlockPos pos, BlockState state) {
    private static final double RADIUS = 3;

    static IgnitionHeatSource findClosest(ServerLevel level, Player player) {
        Vec3 center = player.getBoundingBox().getCenter();
        BlockPos min = BlockPos.containing(center.add(-RADIUS, -RADIUS, -RADIUS));
        BlockPos max = BlockPos.containing(center.add(RADIUS, RADIUS, RADIUS));
        IgnitionHeatSource closest = null;
        double closestDistance = RADIUS * RADIUS;
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            double distance = center.distanceToSqr(Vec3.atCenterOf(pos));
            if (distance > closestDistance || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.FIRE) || state.is(Blocks.LAVA) || state.is(Blocks.LAVA_CAULDRON)
                    || (state.is(BlockTags.CAMPFIRES) && state.getOptionalValue(BlockStateProperties.LIT).orElse(false))) {
                closest = new IgnitionHeatSource(pos.immutable(), state);
                closestDistance = distance;
            }
        }
        return closest;
    }

    boolean extinguish(ServerLevel level, Player player) {
        if (state.is(BlockTags.CAMPFIRES)) {
            if (!level.setBlock(pos, state.setValue(BlockStateProperties.LIT, false), Block.UPDATE_ALL)) return false;
            CampfireBlock.dowse(player, level, pos, state);
            return true;
        }
        BlockState replacement = state.is(Blocks.LAVA_CAULDRON) ? Blocks.CAULDRON.defaultBlockState()
                : Blocks.AIR.defaultBlockState();
        return level.setBlock(pos, replacement, Block.UPDATE_ALL);
    }
}
