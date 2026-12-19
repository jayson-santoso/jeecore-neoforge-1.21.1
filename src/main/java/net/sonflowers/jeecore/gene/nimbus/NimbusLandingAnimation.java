package net.sonflowers.jeecore.gene.nimbus;

/** Timing for two supplied 32x192 landing sheets, each with five visible poses and a blank row. */
public final class NimbusLandingAnimation {
    public static final int LIFETIME = 13;
    private NimbusLandingAnimation() {}
    public static int frameAt(double age) {
        return age < 1 ? 0 : age < 3 ? 1 : age < 6 ? 2 : age < 9 ? 3 : 4;
    }
    public static float opacity(double age) {
        if (age < 0 || age >= LIFETIME) return 0;
        return (float)(.65 * Math.min(1, age) * (1 - smooth((age - 8) / 5)));
    }
    public static double growth(double age) { return .80 + .45 * smooth(age / LIFETIME); }
    /** Short dash landings use the minimum; falls of twenty blocks reach full strength. */
    private static double soundStrength(double distance) { return Math.clamp((distance - 3) / 17, 0, 1); }
    public static float soundPitch(double distance) { return (float)(.5 + .4 * soundStrength(distance)); }
    public static float soundVolume(double distance) { return (float)(.55 + .45 * soundStrength(distance)); }
    public static boolean shouldPlayFallPoof(double distance, double safeDistance, double multiplier) {
        return Double.isFinite(distance) && Double.isFinite(safeDistance) && Double.isFinite(multiplier)
                && distance >= 5 && multiplier > 0 && Math.ceil((distance - safeDistance) * multiplier) > 0;
    }
    private static double smooth(double x) {
        double t = Math.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
