package net.sonflowers.jeecore.gene.nimbus.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.nimbus.NimbusLandingAnimation;
import net.sonflowers.jeecore.gene.nimbus.network.NimbusLandingPayload;
import org.joml.Matrix4f;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;

/** Flat ground-space landing sprites that expand and rotate independently of the moving player. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class NimbusLandingRenderer {
    private record Poof(NimbusLandingPayload data, long started) {}
    private static final ArrayDeque<Poof> POOFS = new ArrayDeque<>();
    private static final ResourceLocation[] TEXTURES = {
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effect/nimbus_landing_poof.png"),
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effect/nimbus_landing_poof1.png")
    };
    private NimbusLandingRenderer() {}
    public static void receive(NimbusLandingPayload payload) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Double.isFinite(payload.position().lengthSqr())) return;
        if (POOFS.size() >= 128) POOFS.removeFirst();
        POOFS.addLast(new Poof(payload, level.getGameTime()));
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) POOFS.clear();
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || POOFS.isEmpty()) return;
        long tick = mc.level.getGameTime();
        POOFS.removeIf(poof -> tick - poof.started >= NimbusLandingAnimation.LIFETIME
                || mc.level.getPlayerByUUID(poof.data.playerId()) == null
                || !mc.level.getPlayerByUUID(poof.data.playerId()).isAlive());
        if (POOFS.isEmpty()) return;
        double now = tick + event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 camera = event.getCamera().getPosition();
        var poofs = new ArrayList<>(POOFS);
        poofs.sort(Comparator.comparingDouble((Poof p) -> p.data.position().distanceToSqr(camera)).reversed());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(NimbusGustRingShader::get);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        Matrix4f matrix = event.getPoseStack().last().pose();
        try {
            for (Poof poof : poofs) {
                var data = poof.data;
                if (data.position().distanceToSqr(camera) > 130 * 130) continue;
                double age = now - poof.started;
                int alpha = (int)(255 * NimbusLandingAnimation.opacity(age));
                if (alpha < 1) continue;
                // Follow local lighting, retaining only a small emissive floor in darkness.
                int light = mc.level.getMaxLocalRawBrightness(BlockPos.containing(data.position().add(0, .1, 0)));
                float brightness = .28f + .57f * Math.clamp(light / 15f, 0, 1);
                RenderSystem.setShaderColor(brightness, brightness, brightness, 1);
                double angle = data.yaw() + data.spin() * Math.clamp(age / NimbusLandingAnimation.LIFETIME, 0, 1);
                double half = Math.clamp(data.size(), .75f, 3f) * NimbusLandingAnimation.growth(age) * .5;
                Vec3 across = new Vec3(Math.cos(angle), 0, Math.sin(angle)).scale(half);
                Vec3 along = new Vec3(-Math.sin(angle), 0, Math.cos(angle)).scale(half);
                Vec3 center = data.position().subtract(camera);
                int frame = NimbusLandingAnimation.frameAt(age);
                float v0 = frame / 6f, v1 = (frame + 1) / 6f;
                var texture = TEXTURES[Math.clamp(data.variant(), 0, 1)];
                RenderSystem.setShaderTexture(0, texture);
                mc.getTextureManager().getTexture(texture).setFilter(false, false);
                BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                vertex(buffer, matrix, center.subtract(across).subtract(along), 0, v0, alpha);
                vertex(buffer, matrix, center.add(across).subtract(along), 1, v0, alpha);
                vertex(buffer, matrix, center.add(across).add(along), 1, v1, alpha);
                vertex(buffer, matrix, center.subtract(across).add(along), 0, v1, alpha);
                BufferUploader.drawWithShader(buffer.buildOrThrow());
            }
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }
    private static void vertex(BufferBuilder b, Matrix4f matrix, Vec3 p, float u, float v, int alpha) {
        b.addVertex(matrix, (float)p.x, (float)p.y, (float)p.z).setUv(u, v).setColor(255, 255, 255, alpha);
    }
}
