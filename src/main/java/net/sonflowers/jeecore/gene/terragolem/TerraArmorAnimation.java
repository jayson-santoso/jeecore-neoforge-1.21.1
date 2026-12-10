package net.sonflowers.jeecore.gene.terragolem;

/**
 * Shares shell transition timing and reversible formation age between server and client.
 */
public final class TerraArmorAnimation {
    public static final int DURATION_TICKS = 30;
    public static final int MASK_START_TICKS = 20;
    public static final int MASK_FORMATION_TICKS = 14;
    public static final int MASK_END_TICKS = MASK_START_TICKS + MASK_FORMATION_TICKS;
    public static final int DROP_TICKS = 14;
    private static final int[][] ORDERS = {{0, 1, 2, 3}, {2, 3, 0, 1}, {0, 3, 1, 2}};

    private TerraArmorAnimation() {}

    public static float smooth(float value) {
        float t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static float formationAge(float progress) {
        float lo = 0, hi = 1;
        for (int i = 0; i < 18; i++) {
            float mid = (lo + hi) / 2;
            if (smooth(mid) < progress) lo = mid; else hi = mid;
        }
        return (lo + hi) / 2 * DURATION_TICKS;
    }

    public static float groupDelay(int group, int seed) {
        if (group == 4) return MASK_START_TICKS;
        int[] order = ORDERS[Math.floorMod(seed, ORDERS.length)];
        for (int rank = 0; rank < order.length; rank++) if (order[rank] == group) return rank * 5.5f;
        return 0;
    }

    public static float sectionNoise(int seed, int group, int section) {
        int hash = seed ^ group * 73471 ^ section * 19349663;
        hash ^= hash >>> 16; hash *= 0x45d9f3b; hash ^= hash >>> 16;
        return (hash & 0xffff) / 65535f;
    }

    public static float sectionDelay(int group, int seed, int section, float horizontal, float height, boolean heavy) {
        float noise = sectionNoise(seed, group, section);
        float sweep = switch (Math.floorMod(seed, 3)) {
            case 0 -> 1 - height;
            case 1 -> horizontal;
            default -> height * .6f + noise * .4f;
        };
        return groupDelay(group, seed) + noise * 2.5f + sweep * 3 + (heavy ? 1 : 0);
    }

    public static float sectionReveal(float age) {
        if (age <= 0) return 0;
        return Math.min(1, ((float) Math.floor(Math.clamp(age / 2.5f, 0, 1) * 3) + 1) / 3);
    }

    public static float sectionBounce(float age) {
        float t = Math.clamp((age - 2.5f) / 3.5f, 0, 1);
        return t > 0 && t < 1 ? .22f * (float) Math.sin(t * Math.PI * 2) * (float) Math.exp(-1.8f * t) : 0;
    }
}
