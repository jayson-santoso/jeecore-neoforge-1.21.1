package net.sonflowers.jeecore.gene.dryad.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;

import java.util.ArrayDeque;

/** Renders the same pixel splat as landing, pinned to the bounced-against surface. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class DryadFruitBounceRenderer {
    private static final int LIFETIME = 10;
    private static final ArrayDeque<Splat> SPLATS = new ArrayDeque<>();
    private static ClientLevel level;

    private record Splat(Vec3 contact, Direction face, double started) {}

    private DryadFruitBounceRenderer() {}

    public static void spawn(Vec3 contact, Direction face) {
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null) return;
        if (SPLATS.size() >= 128) SPLATS.removeFirst();
        SPLATS.addLast(new Splat(contact, face, level.getGameTime()));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null || SPLATS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(true);
        SPLATS.removeIf(splat -> now - splat.started >= LIFETIME);
        if (SPLATS.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var renderType = DryadFruitCubeRenderer.splatRenderType();
        var consumer = buffers.getBuffer(renderType);
        for (Splat splat : SPLATS) {
            if (!splat.contact.closerThan(camera, 96)) continue;
            Vec3 relative = splat.contact.subtract(camera);
            pose.pushPose();
            pose.translate(relative.x, relative.y, relative.z);
            pose.mulPose(splat.face.getRotation());
            int light = LevelRenderer.getLightColor(level, BlockPos.containing(splat.contact));
            DryadFruitCubeRenderer.renderSplat(pose.last(), consumer, light, (float) Math.max(0, now - splat.started));
            pose.popPose();
        }
        buffers.endBatch(renderType);
    }

    private static void syncLevel(ClientLevel current) {
        if (level != current) {
            SPLATS.clear();
            level = current;
        }
    }
}
