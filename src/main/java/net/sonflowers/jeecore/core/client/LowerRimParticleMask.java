package net.sonflowers.jeecore.core.client;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/** Keeps first-person ability particles within the lower arc of the viewport. */
public final class LowerRimParticleMask {
    private final Vec3 origin;
    private final Vector3f forward;
    private final Vector3f left;
    private final Vector3f up;
    private final float horizontalScale;
    private final float verticalScale;

    public LowerRimParticleMask(Camera camera, Matrix4fc projection) {
        origin = camera.getPosition();
        forward = camera.getLookVector();
        left = camera.getLeftVector();
        up = camera.getUpVector();
        horizontalScale = projection.m00();
        verticalScale = projection.m11();
    }

    public boolean visible(double x, double y, double z, float halfWidth, float halfHeight) {
        double dx = x - origin.x;
        double dy = y - origin.y;
        double dz = z - origin.z;
        double depth = dx * forward.x + dy * forward.y + dz * forward.z;
        if (depth <= 0.12) return false;

        double horizontal = Math.abs(dx * left.x + dy * left.y + dz * left.z);
        double vertical = dx * up.x + dy * up.y + dz * up.z;
        // Test the corner closest to the center so large quads also stay below the clear area.
        double innerX = Math.max(0, horizontal - halfWidth) * horizontalScale / depth;
        double topY = (vertical + halfHeight) * verticalScale / depth;
        return topY < -0.45 && innerX * innerX + topY * topY >= 0.72 * 0.72;
    }
}
