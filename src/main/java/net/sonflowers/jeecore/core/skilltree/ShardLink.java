package net.sonflowers.jeecore.core.skilltree;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

import java.lang.reflect.Method;

/**
 * The link to the Elemental Shard balance in the Jeetils mod. Jeecore does not need Jeetils: without it there is no
 * skill tree, and every ability stays unlocked.
 */
final class ShardLink {
    private static Method enabled, balance, take;

    static {
        if (ModList.get().isLoaded("jeetils")) {
            try {
                Class<?> shards = Class.forName("net.jeepack.jeetils.shards.Shards");
                Method balanceMethod = shards.getMethod("balance", ServerPlayer.class);
                Method takeMethod = shards.getMethod("take", ServerPlayer.class, int.class);
                enabled = shards.getMethod("enabled");
                balance = balanceMethod;
                take = takeMethod;
            } catch (ReflectiveOperationException e) {
                LogUtils.getLogger().warn("This Jeetils has no Elemental Shard balance, so the skill tree is off", e);
            }
        }
    }

    private ShardLink() {}

    static boolean available() {
        return enabled != null && (boolean) call(enabled);
    }

    static int balance(ServerPlayer player) {
        return available() ? (int) call(balance, player) : 0;
    }

    /** Takes the price, or takes nothing and returns false. */
    static boolean take(ServerPlayer player, int price) {
        return available() && (price == 0 || (boolean) call(take, player, price));
    }

    private static Object call(Method method, Object... arguments) {
        try {
            return method.invoke(null, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Elemental Shard link failed", e);
        }
    }
}
