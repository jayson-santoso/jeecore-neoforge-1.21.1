package net.sonflowers.jeecore.core.skilltree;

import java.util.Set;

/** What the server last told this client. No client classes in here, so a dedicated server can load it. */
public final class ClientSkills {
    private static SkillTree tree = SkillTree.EMPTY;
    private static Set<String> owned = Set.of();
    private static boolean active;
    private static int balance;
    private static int answers;

    private ClientSkills() {}

    static void setTree(String json) {
        tree = SkillTree.parse(json);
    }

    static void setState(SkillNetwork.State state) {
        active = state.active();
        balance = state.balance();
        owned = Set.copyOf(state.owned());
        answers++;
    }

    public static SkillTree tree() { return tree; }
    public static Set<String> owned() { return owned; }
    public static boolean active() { return active; }
    public static int balance() { return balance; }
    /** Counts the answers, so the screen knows when a purchase was answered. */
    public static int answers() { return answers; }

    public static boolean secondaryLocked(String origin) {
        return active && tree.secondaryLocked(origin, owned);
    }
}
