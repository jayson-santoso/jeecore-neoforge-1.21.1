package net.sonflowers.jeecore.gene.dryad.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

final class DryadPodAnimation {
    static final float LANDING_SETTLE_TICKS = 8;
    private static final float[] LANDING_TIMES = {0, 1.5f, 3.5f, 5.5f, LANDING_SETTLE_TICKS};
    private static final float[] LANDING_HEIGHTS = {1, 0.48f, 1.28f, 0.88f, 1};

    private DryadPodAnimation() {}

    static Quaternionf tumble(float age, float yawDegrees) {
        return Axis.YP.rotationDegrees(tumbleYaw(age, yawDegrees)).mul(Axis.XP.rotationDegrees(age * 28));
    }

    static float tumbleYaw(float age, float yawDegrees) {
        return yawDegrees + age * 14;
    }

    static void scale(PoseStack pose, float height) {
        float width = 1 / Mth.sqrt(height);
        pose.scale(width, height, width);
    }

    static float landingStretch(float age) {
        for (int i = 1; i < LANDING_TIMES.length; i++) {
            if (age <= LANDING_TIMES[i]) {
                float progress = (age - LANDING_TIMES[i - 1]) / (LANDING_TIMES[i] - LANDING_TIMES[i - 1]);
                return Mth.lerp(smooth(progress), LANDING_HEIGHTS[i - 1], LANDING_HEIGHTS[i]);
            }
        }
        return 1;
    }

    static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
