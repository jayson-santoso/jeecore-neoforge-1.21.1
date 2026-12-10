package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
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

import java.util.ArrayDeque;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class PounceImpactBlastRenderer {
    private static final int LIFETIME = 14;
    private static final int UPPERCUT_LIFETIME = 10;
    private static final int DOME_BANDS = 7;
    private static final int DOME_SIDES = 32;
    private static final int RING_SIDES = 64;
    private static final RenderType DOME = RenderType.create("infernal_impact_dome",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final RenderType RINGS = RenderType.create("infernal_impact_rings",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                            JeeCore.MOD_ID, "textures/entity/terragolem/shockwave/ring.png"), false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final ArrayDeque<Blast> BLASTS = new ArrayDeque<>();
    private static ClientLevel level;

    private record Blast(Vec3 origin, double started, boolean uppercut, float scale) {}

    private PounceImpactBlastRenderer() {}

    public static void spawn(Vec3 origin) {
        spawn(origin, false, 1);
    }

    public static void spawnFireball(Vec3 origin) {
        spawn(origin, false, 0.35f);
    }

    public static void spawnUppercut(Vec3 feet) {
        spawn(feet.add(0, 0.055, 0), true, 1);
    }

    private static void spawn(Vec3 origin, boolean uppercut, float scale) {
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null) return;
        if (BLASTS.size() >= 32) BLASTS.removeFirst();
        BLASTS.addLast(new Blast(origin, frameTime(mc.getTimer().getGameTimeDeltaPartialTick(false)), uppercut, scale));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null || BLASTS.isEmpty()) return;
        double now = frameTime(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        BLASTS.removeIf(blast -> now - blast.started() >= (blast.uppercut() ? UPPERCUT_LIFETIME : LIFETIME));
        if (BLASTS.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer dome = buffers.getBuffer(DOME);
        for (Blast blast : BLASTS) {
            if (blast.uppercut()) continue;
            float progress = Mth.clamp((float) (now - blast.started()) / LIFETIME, 0, 1);
            drawDome(dome, matrix, blast.origin().subtract(camera), progress, blast.scale());
        }
        buffers.endBatch(DOME);

        VertexConsumer rings = buffers.getBuffer(RINGS);
        for (Blast blast : BLASTS) {
            Vec3 center = blast.origin().subtract(camera);
            float age = (float) (now - blast.started());
            if (blast.uppercut()) {
                drawRing(rings, matrix, center, age, UPPERCUT_LIFETIME, 0.75f, 2.05f, 0.24f, 0xFF8824, 255);
            } else {
                float scale = blast.scale();
                drawRing(rings, matrix, center.add(0, 0.20 * scale, 0), age, 10,
                        0.58f * scale, 5.0f * scale, 0.48f * scale, 0xFFF4B5, 238);
                drawRing(rings, matrix, center.add(0, 0.22 * scale, 0), age - 1, 12,
                        0.58f * scale, 6.0f * scale, 0.23f * scale, 0xFFDC36, 255);
            }
        }
        buffers.endBatch(RINGS);
    }

    private static void syncLevel(ClientLevel current) {
        if (current != level) {
            BLASTS.clear();
            level = current;
        }
    }

    private static double frameTime(float partialTick) {
        return level.getGameTime() + partialTick;
    }

    private static void drawDome(VertexConsumer vertices, Matrix4f matrix, Vec3 center, float progress, float scale) {
        float fade = 1 - progress;
        float radius = (0.5f + 3.8f * (1 - fade * fade)) * scale;
        int alpha = Math.round(80 * fade * fade);
        for (int band = 0; band < DOME_BANDS; band++) {
            float lower = band * Mth.HALF_PI / DOME_BANDS;
            float upper = (band + 1) * Mth.HALF_PI / DOME_BANDS;
            for (int side = 0; side < DOME_SIDES; side++) {
                float start = side * Mth.TWO_PI / DOME_SIDES;
                float end = (side + 1) * Mth.TWO_PI / DOME_SIDES;
                domeVertex(vertices, matrix, center, radius, lower, start, alpha);
                domeVertex(vertices, matrix, center, radius, upper, start, alpha);
                domeVertex(vertices, matrix, center, radius, upper, end, alpha);
                domeVertex(vertices, matrix, center, radius, lower, end, alpha);
            }
        }
    }

    private static void domeVertex(VertexConsumer vertices, Matrix4f matrix, Vec3 center, float radius,
                                   float elevation, float angle, int alpha) {
        float horizontal = radius * Mth.cos(elevation);
        vertices.addVertex(matrix, (float) center.x + horizontal * Mth.cos(angle),
                        (float) center.y + radius * 0.70f * Mth.sin(elevation),
                        (float) center.z + horizontal * Mth.sin(angle))
                .setColor(255, 245, 179, Math.round(alpha * (1 - 0.45f * Mth.sin(elevation))));
    }

    private static void drawRing(VertexConsumer vertices, Matrix4f matrix, Vec3 center, float age, float duration,
                                 float startRadius, float reach, float width, int rgb, int opacity) {
        if (age < 0 || age >= duration) return;
        float fade = 1 - age / duration;
        float radius = startRadius + reach * (1 - fade * fade);
        int color = Math.round(opacity * Mth.clamp(fade / 0.72f, 0, 1)) << 24 | rgb;
        for (int side = 0; side < RING_SIDES; side++) {
            float start = side * Mth.TWO_PI / RING_SIDES;
            float end = (side + 1) * Mth.TWO_PI / RING_SIDES;
            ringVertex(vertices, matrix, center, start, radius - width, 10, color);
            ringVertex(vertices, matrix, center, start, radius + width, 13, color);
            ringVertex(vertices, matrix, center, end, radius + width, 13, color);
            ringVertex(vertices, matrix, center, end, radius - width, 10, color);
        }
    }

    private static void ringVertex(VertexConsumer vertices, Matrix4f matrix, Vec3 center, float angle,
                                   float radius, float sampleRadius, int color) {
        float x = Mth.cos(angle);
        float z = Mth.sin(angle);
        // Map the mature ring frame onto both bands. Geometry controls each band's thickness.
        float u = (16 + x * sampleRadius) / 32;
        float v = (3 * 32 + 16 + z * sampleRadius) / 192;
        vertices.addVertex(matrix, (float) center.x + radius * x, (float) center.y, (float) center.z + radius * z)
                .setUv(u, v).setColor(color);
    }
}
