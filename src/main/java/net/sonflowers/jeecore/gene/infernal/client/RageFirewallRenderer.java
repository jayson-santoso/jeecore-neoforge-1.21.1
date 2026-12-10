package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayDeque;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class RageFirewallRenderer {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/entity/infernal/rage_firewall.png");
    private static final RenderType FIRE = layer("infernal_rage_firewall", RenderStateShard.TRANSLUCENT_TRANSPARENCY);
    private static final RenderType GLOW = layer("infernal_rage_firewall_glow", RenderStateShard.LIGHTNING_TRANSPARENCY);
    private static final float CENTER_V = 19.5f / 32;
    private static final Ring THICK = new Ring(0, 11, 0.82f, 1.46f, 0, 0.14f, -0.09f, 0.021f);
    private static final Ring THIN = new Ring(1.75f, 12, 0.70f, 0.86f, 0.58f, -0.10f, 0.19f, -0.026f);
    private static final ArrayDeque<Blast> BLASTS = new ArrayDeque<>();
    private static ClientLevel level;

    private record Ring(float delay, float lifetime, float radius, float height,
                        float angle, float pitch, float roll, float spin) {}

    private record Blast(Vec3 origin, double started, float angle) {}

    private RageFirewallRenderer() {}

    private static RenderType layer(String name, RenderStateShard.TransparencyStateShard blend) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, false, false))
                        .setTransparencyState(blend)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    public static void spawn(UUID playerId) {
        Minecraft minecraft = Minecraft.getInstance();
        syncLevel(minecraft.level);
        if (level == null) return;
        var player = level.getPlayerByUUID(playerId);
        if (player == null) return;
        float partialTick = minecraft.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 torso = player.getPosition(partialTick).add(0, player.getBbHeight() * 0.62, 0);
        if (BLASTS.size() >= 32) BLASTS.removeFirst();
        BLASTS.addLast(new Blast(torso, level.getGameTime() + partialTick, -player.getYRot() * Mth.DEG_TO_RAD));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        syncLevel(minecraft.level);
        if (level == null || BLASTS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        BLASTS.removeIf(blast -> now - blast.started() >= THIN.delay() + THIN.lifetime());
        if (BLASTS.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f pose = event.getPoseStack().last().pose();
        var buffers = minecraft.renderBuffers().bufferSource();
        drawBlasts(buffers.getBuffer(FIRE), pose, camera, now, false);
        buffers.endBatch(FIRE);
        drawBlasts(buffers.getBuffer(GLOW), pose, camera, now, true);
        buffers.endBatch(GLOW);
    }

    private static void drawBlasts(VertexConsumer vertices, Matrix4f pose, Vec3 camera, double now, boolean glow) {
        for (Blast blast : BLASTS) {
            Vec3 origin = blast.origin().subtract(camera);
            float age = (float) (now - blast.started());
            drawRing(vertices, pose, origin, age, blast.angle(), THICK, glow);
            drawRing(vertices, pose, origin, age, blast.angle(), THIN, glow);
        }
    }

    private static void drawRing(VertexConsumer vertices, Matrix4f pose, Vec3 origin, float age,
                                 float angle, Ring ring, boolean glow) {
        float time = age - ring.delay();
        if (time < 0 || time >= ring.lifetime()) return;
        float progress = time / ring.lifetime();
        float remaining = 1 - progress;
        float radius = ring.radius() * (3 - 2 * remaining * remaining);
        float yaw = angle + ring.angle() + time * ring.spin();
        float fade = Mth.clamp(remaining / 0.61f, 0, 1);
        float height = ring.height() * (0.78f + 0.29f * Mth.sin(progress * Mth.PI) - 0.37f * progress);
        float flicker = 0.82f + 0.11f * Mth.sin(time * 2.3f + ring.angle())
                + 0.07f * Mth.sin(time * 4.1f);

        Vec3 center = origin.add(0, 0.16 * progress, 0);
        Vec3 up = rotate(new Vec3(0, 1, 0), ring, yaw);
        Vec3[] corners = {
                center.add(rotate(new Vec3(-radius, 0, -radius), ring, yaw)),
                center.add(rotate(new Vec3(radius, 0, -radius), ring, yaw)),
                center.add(rotate(new Vec3(radius, 0, radius), ring, yaw)),
                center.add(rotate(new Vec3(-radius, 0, radius), ring, yaw))
        };
        for (int side = 0; side < corners.length; side++) {
            int next = (side + 1) % corners.length;
            float startHeight = cornerHeight(height, time, side);
            float endHeight = cornerHeight(height, time, next);
            if (glow) {
                drawSide(vertices, pose, corners[side], corners[next], up, startHeight * 1.28f, endHeight * 1.28f,
                        side, 0xFF8422, Math.round(55 * fade * flicker));
                drawSide(vertices, pose, corners[side], corners[next], up, startHeight * 0.62f, endHeight * 0.62f,
                        side, 0xFFF4BC, Math.round(165 * fade * flicker));
            } else {
                drawSide(vertices, pose, corners[side], corners[next], up, startHeight, endHeight,
                        side, 0xFFFFFF, Math.round(240 * fade));
            }
        }
    }

    private static Vec3 rotate(Vec3 offset, Ring ring, float yaw) {
        return offset.zRot(ring.roll()).xRot(ring.pitch()).yRot(yaw);
    }

    private static float cornerHeight(float height, float time, int corner) {
        return height * (1 + 0.18f * Mth.sin(time * 1.29f + corner * 1.47f));
    }

    private static void drawSide(VertexConsumer vertices, Matrix4f pose, Vec3 start, Vec3 end, Vec3 up,
                                 float startHeight, float endHeight, int side, int rgb, int alpha) {
        Vec3 startUp = up.scale(startHeight);
        Vec3 endUp = up.scale(endHeight);
        float left = side % 2;
        float right = 1 - left;
        int color = alpha << 24 | rgb;
        vertex(vertices, pose, start.add(startUp.scale(CENTER_V)), left, 0, color);
        vertex(vertices, pose, start.add(startUp.scale(CENTER_V - 1)), left, 1, color);
        vertex(vertices, pose, end.add(endUp.scale(CENTER_V - 1)), right, 1, color);
        vertex(vertices, pose, end.add(endUp.scale(CENTER_V)), right, 0, color);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f pose, Vec3 point, float u, float v, int color) {
        vertices.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setUv(u, v).setColor(color);
    }

    private static void syncLevel(ClientLevel current) {
        if (current == level) return;
        BLASTS.clear();
        level = current;
    }
}
