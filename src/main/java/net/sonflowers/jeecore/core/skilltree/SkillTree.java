package net.sonflowers.jeecore.core.skilltree;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The parsed skill tree. All upgrades, prices and texts come from data/jeecore/skill_tree.json. This class has no
 * Minecraft types, so the rules can be checked without starting the game.
 */
public final class SkillTree {
    /** Cooldown upgrades of one ability together never take off more than this. */
    public static final double MAX_COOLDOWN_CUT = 0.6;
    public static final SkillTree EMPTY = new SkillTree(false, false, Map.of());

    /**
     * One upgrade. effect is "cooldown" (target primary, secondary or special; amount 0.1 is 10% shorter),
     * "unlock" (target secondary) or "attribute" (target is the attribute id).
     */
    public record Node(String id, String origin, boolean major, int price, int x, int y, List<String> after,
                       String icon, String name, String text, String effect, String target, double amount,
                       String operation) {}

    public final boolean enabled;
    public final boolean lockSecondary;
    private final Map<String, Node> nodes;

    private SkillTree(boolean enabled, boolean lockSecondary, Map<String, Node> nodes) {
        this.enabled = enabled;
        this.lockSecondary = lockSecondary;
        this.nodes = nodes;
    }

    public Node node(String id) {
        return nodes.get(id);
    }

    public Collection<Node> all() {
        return nodes.values();
    }

    public List<Node> of(String origin) {
        return nodes.values().stream().filter(node -> node.origin().equals(origin)).toList();
    }

    /** A first upgrade is always open. Any other one needs at least one connected upgrade before it. */
    public static boolean open(Node node, Collection<String> owned) {
        return node.after().isEmpty() || node.after().stream().anyMatch(owned::contains);
    }

    public boolean secondaryLocked(String origin, Collection<String> owned) {
        if (!lockSecondary) return false;
        boolean locked = false;
        for (Node node : nodes.values()) {
            if (!node.origin().equals(origin) || !node.effect().equals("unlock")) continue;
            if (owned.contains(node.id())) return false;
            locked = true;
        }
        return locked;
    }

    /** What is left of a cooldown, for example 0.9 with one 10% upgrade. */
    public double cooldownFactor(String origin, Collection<String> owned, String ability) {
        double cut = 0;
        for (Node node : nodes.values()) {
            if (node.origin().equals(origin) && node.effect().equals("cooldown") && node.target().equals(ability)
                    && owned.contains(node.id())) cut += node.amount();
        }
        return 1 - Math.min(MAX_COOLDOWN_CUT, cut);
    }

    /** Throws IllegalArgumentException with the upgrade's id when the file has a mistake. */
    public static SkillTree parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        Map<String, Node> nodes = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> tree : root.getAsJsonObject("trees").entrySet()) {
            for (JsonElement element : tree.getValue().getAsJsonArray()) {
                Node node = node(tree.getKey(), element.getAsJsonObject());
                if (nodes.put(node.id(), node) != null) throw bad(node.id(), "is in the file twice");
            }
        }
        for (Node node : nodes.values()) {
            for (String id : node.after()) {
                Node before = nodes.get(id);
                if (before == null || !before.origin().equals(node.origin())) throw bad(node.id(), "comes after unknown " + id);
            }
        }
        Set<String> reached = new HashSet<>();
        for (boolean more = true; more; ) {
            more = false;
            for (Node node : nodes.values()) if (open(node, reached)) more |= reached.add(node.id());
        }
        for (Node node : nodes.values()) if (!reached.contains(node.id())) throw bad(node.id(), "can never be reached");
        return new SkillTree(root.get("enabled").getAsBoolean(), root.get("lock_secondary").getAsBoolean(), nodes);
    }

    private static Node node(String origin, JsonObject o) {
        String id = origin + "/" + o.get("id").getAsString();
        if (!id.matches("[a-z0-9_/]+")) throw bad(id, "needs a plain id: a to z, 0 to 9 and _");
        List<String> after = new ArrayList<>();
        JsonArray list = o.getAsJsonArray("after");
        if (list != null) for (JsonElement one : list) after.add(origin + "/" + one.getAsString());
        JsonObject effect = o.getAsJsonObject("effect");
        String kind = effect.get("type").getAsString(), target = effect.get("target").getAsString();
        double amount = effect.has("amount") ? effect.get("amount").getAsDouble() : 0;
        String operation = effect.has("operation") ? effect.get("operation").getAsString() : "add_value";
        boolean known = switch (kind) {
            case "cooldown" -> List.of("primary", "secondary", "special").contains(target) && amount > 0 && amount < 1;
            case "unlock" -> target.equals("secondary");
            case "attribute" -> List.of("add_value", "add_multiplied_base", "add_multiplied_total").contains(operation);
            default -> false;
        };
        if (!known) throw bad(id, "has an unknown effect");
        int price = o.get("price").getAsInt();
        if (price < 0) throw bad(id, "has a price below 0");
        return new Node(id, origin, o.has("major") && o.get("major").getAsBoolean(), price, o.get("x").getAsInt(),
                o.get("y").getAsInt(), List.copyOf(after), o.get("icon").getAsString(), o.get("name").getAsString(),
                o.get("text").getAsString(), kind, target, amount, operation);
    }

    private static IllegalArgumentException bad(String id, String problem) {
        return new IllegalArgumentException("skill_tree.json: " + id + " " + problem);
    }
}
