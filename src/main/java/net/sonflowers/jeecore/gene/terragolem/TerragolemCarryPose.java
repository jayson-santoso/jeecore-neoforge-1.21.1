package net.sonflowers.jeecore.gene.terragolem;

import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** The anchor used by server collision and by the renderer between movement packets. */
public final class TerragolemCarryPose {
    private TerragolemCarryPose() {}

    public static Vec3 position(Player holder, Mob mob, Vec3 feet, float yaw) {
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        double side = holder.getMainArm() == HumanoidArm.RIGHT ? -0.20 : 0.20;
        double combinedHalfWidth = (holder.getBbWidth() + mob.getBbWidth()) * 0.5;
        Vec3 offset = forward.scale(combinedHalfWidth + 0.28).add(right.scale(side));
        // Keep the axis-aligned hitboxes apart even when the larger armored holder turns diagonally.
        double axisDistance = Math.max(Math.abs(offset.x), Math.abs(offset.z));
        double clearance = combinedHalfWidth + 0.12;
        if (axisDistance < clearance) offset = offset.scale(clearance / axisDistance);
        double lift = Math.max(holder.getBbHeight() * 0.20, holder.getBbHeight() * 0.78 - mob.getBbHeight() * 0.52);
        return feet.add(offset).add(0, lift, 0);
    }

    public static void faceOutward(Mob mob, float yaw) {
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setXRot(0.0f);
    }
}
