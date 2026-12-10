package net.sonflowers.jeecore.gene.nimbus;

/** Pixel silhouette and animation timing for the three stacked Nimble HUD chevrons. */
public final class WindrunnerHudArrows {
    private static final String[] MASK = {
            "....#....",
            "...###...",
            "..#####..",
            ".###.###.",
            "###...###",
            "##.....##"
    };
    public static final int WIDTH = MASK[0].length();
    public static final int HEIGHT = MASK.length;
    public static final int BORDER = 1;
    // Leave one clear pixel between the full bordered bounds of neighboring arrows.
    public static final int STRIDE = HEIGHT + BORDER * 2 + 1;
    public static final int STACK_HEIGHT = HEIGHT + STRIDE * 2;
    private static final int[][] RANK = new int[HEIGHT][WIDTH];
    private static final int PIXELS;

    static {
        int count = 0;
        // Fill paired pixels bottom-to-top, working inward from both edges of each row.
        for (int y = HEIGHT - 1; y >= 0; y--) {
            for (int inset = 0; inset <= WIDTH / 2; inset++) {
                int right = WIDTH - 1 - inset;
                if (contains(inset, y)) RANK[y][inset] = ++count;
                if (right != inset && contains(right, y)) RANK[y][right] = ++count;
            }
        }
        PIXELS = count;
    }

    private WindrunnerHudArrows() {}

    public static boolean contains(int x, int y) {
        return x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT && MASK[y].charAt(x) == '#';
    }

    public static boolean border(int x, int y) {
        if (contains(x, y)) return false;
        for (int dy = -BORDER; dy <= BORDER; dy++) {
            for (int dx = -BORDER; dx <= BORDER; dx++) if (contains(x + dx, y + dy)) return true;
        }
        return false;
    }

    /** Earned arrows stay filled through stage hysteresis; the next arrow shows partial progress. */
    public static float fill(float momentum, int stage, int arrow) {
        return arrow < stage ? 1 : Math.clamp((momentum - arrow * 25) / 25, 0, 1);
    }

    public static boolean filled(int x, int y, float fill) {
        return contains(x, y) && RANK[y][x] <= (int)Math.floor(Math.clamp(fill, 0, 1) * PIXELS);
    }

    public static int top(int arrow) {
        return (2 - arrow) * STRIDE;
    }

    /** A narrow stepped crest travels upward through the entire stack, then repeats. */
    public static float wave(int row, double ticks) {
        int phase = Math.floorMod((long)Math.floor(ticks * .85) + row, STACK_HEIGHT + 12);
        return switch (phase) {
            case 0 -> .90f;
            case 1 -> .58f;
            case 2 -> .24f;
            default -> 0;
        };
    }
}
