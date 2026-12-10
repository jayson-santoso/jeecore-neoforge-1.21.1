package net.sonflowers.jeecore.gene.infernal.client;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public final class IgnitionFireballAnimation {
    private static final int DURATION_MS = 430;
    private static final Map<Player, Long> THROWS = new WeakHashMap<>();

    private IgnitionFireballAnimation() {}

    public static void start(int playerId) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(playerId) instanceof Player player) {
            THROWS.put(player, Util.getMillis());
        }
    }

    public static float progress(Player player) {
        Long start = THROWS.get(player);
        if (start == null) return -1;
        long elapsed = Util.getMillis() - start;
        if (elapsed >= DURATION_MS || !player.isAlive()) {
            THROWS.remove(player);
            return -1;
        }
        return elapsed / (float) DURATION_MS;
    }
}
