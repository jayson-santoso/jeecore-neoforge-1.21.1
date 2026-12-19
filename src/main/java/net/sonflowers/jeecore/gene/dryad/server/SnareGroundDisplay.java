package net.sonflowers.jeecore.gene.dryad.server;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

/** A thin cover of the new ground briefly lifts above the solid block underneath. */
final class SnareGroundDisplay extends Display.BlockDisplay {
    private final BlockState surface;
    private final int startTick;
    private final int liftDelay;
    private final int settleTick;
    private final float peak;
    private final float settleBump;

    SnareGroundDisplay(ServerLevel level, BlockPos pos, BlockState surface, int startTick) {
        super(EntityType.BLOCK_DISPLAY, level);
        this.surface = surface;
        this.startTick = startTick;
        liftDelay = 2 + level.random.nextInt(2);
        settleTick = liftDelay + 2;
        peak = 0.025f + level.random.nextFloat() * 0.050f;
        settleBump = peak * (0.21f + level.random.nextFloat() * 0.29f);
        // Vanilla samples light at the display entity's origin, independently of its transform.
        // Put that origin in the air above the tile so the display follows ambient lighting.
        setPos(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
        setNoGravity(true);
        animate(0.004f, 0);
    }

    boolean advance(int tick) {
        if (isRemoved()) return true;
        int age = tick - startTick;
        if (age == liftDelay) animate(peak, 2);
        if (age == settleTick) animate(settleBump, 2);
        if (age == settleTick + 2) animate(0.004f, 2);
        if (age < settleTick + 5) return false;
        discard();
        return true;
    }

    private void animate(float lift, int duration) {
        var transform = new Matrix4f().translate(-0.5f, lift - 0.125f, -0.5f).scale(1, 0.125f, 1);
        var tag = SnareDisplayTransforms.animation(transform, duration, 2, 2);
        tag.put("block_state", NbtUtils.writeBlockState(surface));
        super.readAdditionalSaveData(tag);
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
