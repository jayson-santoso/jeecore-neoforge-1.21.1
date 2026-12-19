package net.sonflowers.jeecore.gene.nimbus;

/** Tracks actual descent independently of Nimbus's per-tick fall-distance reset. */
public final class NimbusLandingTrace {
    public record Landing(double distance, boolean dash) {}
    private boolean initialized, airborne, dashPending;
    private double previousY, descent;

    public void beginDash() { dashPending = true; }
    public boolean finishDash() {
        boolean pending = dashPending;
        dashPending = false;
        return pending;
    }

    public Landing sample(double y, boolean grounded, boolean resetFall) {
        if (!initialized) {
            initialized = true;
            previousY = y;
            airborne = !grounded;
            return null;
        }
        double drop = previousY - y;
        if (resetFall) descent = 0;
        else if (drop > 0 && (airborne || !grounded)) descent += drop;
        previousY = y;
        boolean landed = grounded && airborne;
        airborne = !grounded;
        if (!landed) return null;
        Landing result = new Landing(descent, finishDash());
        descent = 0;
        return result;
    }
}
