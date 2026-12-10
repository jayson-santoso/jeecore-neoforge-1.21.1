package net.sonflowers.jeecore.gene.dryad;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class DryadFruitFlight {
    public static final int MAX_TICKS = 80;
    public static final int WINDUP_TICKS = 3;
    public static final float RELEASE_STRETCH = 1.22f;

    private DryadFruitFlight() {}

    public static Launch launch(Player player, float partialTick) {
        Vec3 look = player.getViewVector(partialTick);
        Vec3 eye = player.getEyePosition(partialTick);
        Vec3 start = handPoint(player, partialTick, 1);
        BlockHitResult obstruction = trace(player.level(), eye, start);
        if (obstruction.getType() == HitResult.Type.BLOCK) {
            Vec3 offset = obstruction.getLocation().subtract(eye);
            start = eye.add(offset.scale(Math.max(0, 1 - 0.035 / Math.max(0.035, offset.length()))));
        }
        return new Launch(start, look.scale(0.72).add(0, 0.16, 0));
    }

    public static Vec3 handPoint(Player player, float partialTick, float reach) {
        Vec3 look = player.getViewVector(partialTick);
        Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(partialTick) + 90);
        Vec3 up = right.cross(look);
        float side = player.getMainArm().getOpposite() == HumanoidArm.RIGHT ? 1 : -1;
        return player.getEyePosition(partialTick)
                .add(look.scale(0.59 + 0.36 * reach))
                .add(right.scale(side * (0.50 - 0.20 * reach)))
                .add(up.scale(-0.34 + 0.13 * reach));
    }

    public static BlockHitResult trace(Level level, Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
    }

    public static Vec3 nextVelocity(Vec3 velocity) {
        return velocity.add(0, -0.095, 0).scale(0.985);
    }

    /** A soft fruit loses momentum both along and away from the surface on impact. */
    public static Vec3 bounceVelocity(Vec3 incoming, Direction face) {
        Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
        double normalSpeed = incoming.dot(normal);
        Vec3 tangent = incoming.subtract(normal.scale(normalSpeed));
        return nextVelocity(tangent.scale(0.65).add(normal.scale(Math.max(0, -normalSpeed * 0.38))));
    }

    public record Launch(Vec3 position, Vec3 velocity) {}
}
