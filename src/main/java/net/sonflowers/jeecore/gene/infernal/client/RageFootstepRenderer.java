package net.sonflowers.jeecore.gene.infernal.client;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class RageFootstepRenderer {
    private static final float LIFETIME = 9;
    private static final Map<UUID, Stride> STRIDES = new HashMap<>();
    private static final ArrayDeque<Footstep> FOOTSTEPS = new ArrayDeque<>();
    private static ClientLevel level;

    private record Stride(int step, long seen) {}
    private record Footstep(Vec3 position, float scale, long started) {}

    private RageFootstepRenderer() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        syncLevel(minecraft.level);
        if (level == null || minecraft.isPaused()) return;
        long now = level.getGameTime();
        FOOTSTEPS.removeIf(step -> now - step.started() >= LIFETIME);
        for (Player player : level.players()) {
            if (!player.isAlive() || player.isInvisible() || player.isSpectator() || !player.onGround()
                    || player.isInWater() || !RageManager.isRaging(player.getUUID())) continue;
            if (player.position().subtract(player.getPosition(0)).horizontalDistanceSqr() < 0.0006) continue;

            // Vanilla legs alternate their forward swing every half-cycle.
            int step = Mth.floor(player.walkAnimation.position() * 0.6662f / Mth.PI);
            Stride previous = STRIDES.put(player.getUUID(), new Stride(step, now));
            if (previous != null && previous.step() == step) continue;
            Vec3 forward = Vec3.directionFromRotation(0, player.yBodyRot);
            Vec3 right = new Vec3(-forward.z, 0, forward.x);
            float scale = player.getScale();
            double side = step % 2 == 0 ? -0.12 : 0.12;
            Vec3 position = player.position().add(right.scale(side * scale)).add(forward.scale(0.14 * scale));
            if (FOOTSTEPS.size() >= 256) FOOTSTEPS.removeFirst();
            FOOTSTEPS.addLast(new Footstep(position, scale, now));
        }
        STRIDES.values().removeIf(stride -> now - stride.seen() > 5);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        syncLevel(minecraft.level);
        if (level == null || FOOTSTEPS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        var pose = event.getPoseStack().last().pose();
        var buffers = minecraft.renderBuffers().bufferSource();
        var vertices = buffers.getBuffer(RageFlameGeyser.LAYER);
        var quads = RageFlameGeyser.fireQuads(minecraft);
        for (Footstep step : FOOTSTEPS) {
            float age = (float) (now - step.started());
            if (age >= LIFETIME) continue;
            RageFlameGeyser.renderFootstep(vertices, pose, step.position().subtract(camera),
                    age * RageFlameGeyser.LIFETIME / LIFETIME, step.scale(), quads);
        }
        buffers.endBatch(RageFlameGeyser.LAYER);
    }

    private static void syncLevel(ClientLevel current) {
        if (current == level) return;
        STRIDES.clear();
        FOOTSTEPS.clear();
        level = current;
    }
}
