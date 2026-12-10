package net.sonflowers.jeecore.gene.terragolem.server;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Clears only growth-obstructing blocks after preflighting hardness and break permissions.
 * Obsidian-hard, unbreakable, unloaded, border, and entity obstructions prevent transformation.
 */
public final class TerraArmorSpace {
    private static final int MAX_SCAN_VOLUME = 4096;
    private static final int MAX_BREAK_BLOCKS = 128;
    private record Obstruction(BlockPos pos, BlockState state) {}

    private TerraArmorSpace() {}

    public static boolean makeRoom(ServerPlayer player, AABB box) {
        var level = player.serverLevel();
        BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ).offset(-1, -1, -1);
        BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ).offset(1, 1, 1);
        long volume = (long) (max.getX()-min.getX()+1) * (max.getY()-min.getY()+1) * (max.getZ()-min.getZ()+1);
        if (volume > MAX_SCAN_VOLUME || !level.hasChunksAt(min, max)
                || !level.getWorldBorder().isWithinBounds(box) || !level.getEntityCollisions(player, box).isEmpty()) return false;
        if (level.noCollision(player, box)) return true;
        float obsidianHardness = Blocks.OBSIDIAN.defaultBlockState().getDestroySpeed(level, player.blockPosition());
        List<Obstruction> blockers = new ArrayList<>();
        var context = CollisionContext.of(player);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            boolean intersects = state.getCollisionShape(level, pos, context).toAabbs().stream()
                    .anyMatch(shape -> box.intersects(shape.move(pos)));
            if (!intersects) continue;
            float hardness = state.getDestroySpeed(level, pos);
            if (!Float.isFinite(hardness) || hardness < 0 || hardness >= obsidianHardness
                    || !level.mayInteract(player, pos)
                    || player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())) return false;
            blockers.add(new Obstruction(pos.immutable(), state));
            if (blockers.size() > MAX_BREAK_BLOCKS) return false;
        }
        // Check every block before removing any: a single hard/protected block vetoes the batch.
        for (Obstruction blocker : blockers) {
            var event = new BlockEvent.BreakEvent(level, blocker.pos, blocker.state, player);
            NeoForge.EVENT_BUS.post(event);
            if (event.isCanceled()) return false;
        }
        for (Obstruction blocker : blockers) {
            if (!level.getBlockState(blocker.pos).equals(blocker.state)) return false;
        }
        if (!level.getEntityCollisions(player, box).isEmpty()) return false;
        for (Obstruction blocker : blockers) {
            BlockState current = level.getBlockState(blocker.pos);
            if (current.isAir()) continue; // A neighboring multi-block part may already have gone.
            if (!current.equals(blocker.state) || !level.destroyBlock(blocker.pos, true, player)) return false;
        }
        return level.noCollision(player, box);
    }
}
