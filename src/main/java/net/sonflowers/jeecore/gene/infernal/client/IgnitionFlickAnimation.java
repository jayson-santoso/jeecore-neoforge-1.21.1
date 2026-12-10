package net.sonflowers.jeecore.gene.infernal.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.Util;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class IgnitionFlickAnimation {
    static final int COMBUSTION_FRAMES = 7;
    static final int SPARK_FRAMES = 5;
    private static final float TICKS_PER_FRAME = 1.25f;
    private static final int PUNCH_DURATION_MS = 350;
    private static Flick flick;
    private static LocalPlayer punchingPlayer;
    private static long punchStarted;

    public record Flick(LocalPlayer player, double start, boolean ignited) {
        public float age() {
            return (float) Math.max(0, time(player) - start);
        }

        public int frame() {
            return (int) (age() / TICKS_PER_FRAME);
        }
    }

    private IgnitionFlickAnimation() {}

    public static void start(boolean ignited) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !minecraft.options.getCameraType().isFirstPerson()) return;
        flick = new Flick(minecraft.player, time(minecraft.player), ignited);
    }

    public static Flick active() {
        if (flick != null) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player != flick.player() || !player.isAlive() || RageManager.isRaging(player.getUUID())
                    || flick.frame() >= (flick.ignited() ? COMBUSTION_FRAMES : SPARK_FRAMES)) flick = null;
        }
        return flick;
    }

    public static void beginPunch(LocalPlayer player) {
        if (punchProgress(player) >= 0) return;
        flick = null;
        punchingPlayer = player;
        punchStarted = Util.getMillis();
    }

    public static float punchProgress(LocalPlayer player) {
        if (player == null || player != punchingPlayer) return -1;
        long age = Util.getMillis() - punchStarted;
        if (!player.isAlive() || RageManager.isRaging(player.getUUID()) || age >= PUNCH_DURATION_MS) {
            punchingPlayer = null;
            return -1;
        }
        return age / (float) PUNCH_DURATION_MS;
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.isInvisible() || player.isSpectator() || player.isScoping()) return;
        boolean customMotion = punchProgress(player) >= 0 || IgnitionFireballAnimation.progress(player) >= 0;
        if (event.getHand() == InteractionHand.OFF_HAND && !event.getItemStack().isEmpty()) {
            boolean armed = !RageManager.isRaging(player.getUUID()) && InfernalChargeVfxRenderer.isIgnitionArmed(player);
            if (customMotion || armed || active() != null) event.setCanceled(true);
        } else if (customMotion && event.getHand() == InteractionHand.MAIN_HAND
                && event.getItemStack().is(Items.FILLED_MAP) && player.getOffhandItem().isEmpty()) {
            // A two-handed map otherwise draws a second offhand over the jab.
            event.setCanceled(true);
        }
    }

    private static double time(LocalPlayer player) {
        return player.level().getGameTime() + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
    }
}
