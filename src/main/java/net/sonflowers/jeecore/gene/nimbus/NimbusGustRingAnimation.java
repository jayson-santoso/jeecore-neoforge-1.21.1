package net.sonflowers.jeecore.gene.nimbus;

/** Continuous poses for three four-sided sprite hoops, with no extruded ring geometry. */
public final class NimbusGustRingAnimation {
    public static final int RINGS = 3;
    public static final int SIDES = 4;
    public record Pose(double radius, double halfHeight, double rotation, double tiltX,
                       double tiltZ, double bob, double opacity) {}
    public record Point(double x, double y, double z) {}
    private NimbusGustRingAnimation() {}

    public static Pose pose(int ring, double age, double charge, double exit, int chargeTicks) {
        double q = Math.clamp(charge, 0, 1), end = Math.clamp(exit, 0, 1);
        double enter = smooth((age - ring * .7) / 8);
        double growth = .015 + enter * .985;
        double time = Math.max(0, age), duration = Math.max(1, chargeTicks);
        double active = Math.min(time, duration);
        // Integrate the speed ramp rather than multiplying age by a changing speed.
        double spin = (.075 + ring * .019) * time
                + .22 * (active * active * active / (3 * duration * duration) + Math.max(0, time - duration));
        double direction = ring == 1 ? -1 : 1;
        double phase = ring * 2.17;
        double instability = .025 + q * q * .30;
        // Give the tall middle wisp enough horizontal span to retain its sprite proportions.
        double radius = (.48 + ring * .125) * (ring == 1 ? 1.65 : 1) * growth
                * (1 + (.025 + q * q * .055) * Math.sin(time * .29 + phase)) + end * .18;
        double heightBase = ring == 1 ? .18 : ring == 0 ? .045 : .085;
        double heightPulse = 1 + (ring == 1 ? .10 : .22) * Math.sin(time * .31 + phase);
        // Share height growth so the middle band is always tallest, even during entry.
        double heightGrowth = .015 + .985 * smooth(age / 8);
        return new Pose(radius, heightBase * heightPulse * (.85 + q * .45) * heightGrowth,
                phase + direction * spin,
                direction * (.17 + ring * .13) + instability * Math.sin(time * .43 + phase),
                Math.sin(phase + .8) * .32 + instability * .8 * Math.cos(time * .37 + ring),
                ((ring - 1) * .12 + (.018 + q * q * .04) * Math.sin(time * .24 + phase)) * growth,
                chargeOpacity(q) * enter * (1 - end));
    }

    public static double chargeOpacity(double charge) {
        return .50 + .40 * Math.clamp(charge, 0, 1);
    }

    public static double glowStrength(double charge) {
        double q = Math.clamp(charge, 0, 1);
        return .13 + .23 * q * q;
    }

    /** Two traveling waves around the square; integer corners share exactly the same offset. */
    public static double flutter(double perimeter, double age, int ring, double charge) {
        return (.035 + .055 * Math.clamp(charge, 0, 1))
                * (Math.sin(perimeter * Math.PI - age * .65 + ring * 2.17)
                + .3 * Math.sin(perimeter * Math.PI * 2 + age * .43 + ring));
    }

    /** Continuous material coordinate around all four faces, accelerating with the charge. */
    public static double flow(double perimeter, double age, int ring) {
        double time = Math.max(0, age), active = Math.min(time, 24);
        double travel = .045 * time + .10 * (active * active * active / (3 * 24 * 24)
                + Math.max(0, time - 24));
        return perimeter + ring * .63 + (ring == 1 ? -travel : travel);
    }

    /** Adjacent sides reuse precisely the same corner positions, including the closing corner. */
    public static Point corner(Pose pose, int corner, boolean top) {
        int index = Math.floorMod(corner, SIDES);
        double x = (index == 0 || index == 3 ? -1 : 1) * pose.radius;
        double z = (index < 2 ? -1 : 1) * pose.radius;
        double y = top ? pose.halfHeight : -pose.halfHeight;
        double rx = x * Math.cos(pose.rotation) - z * Math.sin(pose.rotation);
        double rz = x * Math.sin(pose.rotation) + z * Math.cos(pose.rotation);
        double ry = y * Math.cos(pose.tiltX) - rz * Math.sin(pose.tiltX);
        double zz = y * Math.sin(pose.tiltX) + rz * Math.cos(pose.tiltX);
        return new Point(rx * Math.cos(pose.tiltZ) - ry * Math.sin(pose.tiltZ),
                rx * Math.sin(pose.tiltZ) + ry * Math.cos(pose.tiltZ) + pose.bob, zz);
    }

    private static double smooth(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
