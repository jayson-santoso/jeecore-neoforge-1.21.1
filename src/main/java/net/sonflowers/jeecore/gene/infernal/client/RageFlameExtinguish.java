package net.sonflowers.jeecore.gene.infernal.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class RageFlameExtinguish {
    static final int FRAMES = 5;
    private static final int TICKS_PER_FRAME = 2;
    private static final Set<UUID> BURNING = new HashSet<>();
    private static final Map<UUID, Long> EXTINGUISHED_AT = new HashMap<>();
    private static ClientLevel level;

    private RageFlameExtinguish() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != level) {
            BURNING.clear();
            EXTINGUISHED_AT.clear();
            level = current;
        }
        if (level == null) return;
        long now = level.getGameTime();
        BURNING.removeIf(id -> level.getPlayerByUUID(id) == null);
        EXTINGUISHED_AT.values().removeIf(start -> now - start >= FRAMES * TICKS_PER_FRAME);
        for (Player player : level.players()) {
            UUID id = player.getUUID();
            if (!player.isAlive()) {
                BURNING.remove(id);
                EXTINGUISHED_AT.remove(id);
            } else if (RageManager.isRaging(id)) {
                BURNING.add(id);
                EXTINGUISHED_AT.remove(id);
            } else if (BURNING.remove(id)) {
                EXTINGUISHED_AT.put(id, now);
            }
        }
    }

    static int frame(Player player) {
        if (player.level() != level || level == null || RageManager.isRaging(player.getUUID())) return -1;
        Long start = EXTINGUISHED_AT.get(player.getUUID());
        if (start == null) return -1;
        long age = level.getGameTime() - start;
        return age >= 0 && age < FRAMES * TICKS_PER_FRAME ? (int) (age / TICKS_PER_FRAME) : -1;
    }
}
