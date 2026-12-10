package net.sonflowers.jeecore.gene.terragolem.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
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
import net.sonflowers.jeecore.gene.terragolem.network.TerraArmorShockwavePayload;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerraArmorShockwaveRenderer {
    private static final float LARGE_RING_TRAVEL_TICKS = 9;
    private static final float SMALL_RING_TRAVEL_TICKS = 13;
    private static final float RING_FADE_START = 0.50f;
    private static final float RING_FADE_END = 0.95f;
    private static final double RING_SCALE = 1.25;
    private static final double FLASH_SCALE = 1.35;
    private static final float SIDE_ANGLE = Mth.PI / 6;
    private static final float UV_INSET = 0.5f / 32;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final int[] CRIT_TANS = {0xDEBD9C, 0xD7B18E, 0xE4C5A4, 0xDDB89A};
    private static final Sprite IMPACT = new Sprite("punch", 3);
    private static final Sprite SIDE_WIDE = new Sprite("punch2", 3);
    private static final Sprite SIDE_NARROW = new Sprite("punch3", 3);
    private static final Sprite RING = new Sprite("ring", 6);
    private static final ArrayDeque<Burst> BURSTS = new ArrayDeque<>();
    private static ClientLevel level;

    private record Burst(TerraArmorShockwavePayload wave, double started, int tint) {}

    private record Sprite(RenderType layer, int frames) {
        Sprite(String name, int frames) {
            this(RenderType.create("terra_armor_shockwave_" + name, DefaultVertexFormat.POSITION_TEX_COLOR,
                    VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                            .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                                    JeeCore.MOD_ID, "textures/entity/terragolem/shockwave/" + name + ".png"), false, false))
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)), frames);
        }
    }

    private TerraArmorShockwaveRenderer() {}

    public static void spawn(TerraArmorShockwavePayload wave) {
        Minecraft minecraft = Minecraft.getInstance();
        if (syncLevel(minecraft) == null) return;
        if (BURSTS.size() >= 48) BURSTS.removeFirst();
        double now = level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        BURSTS.addLast(new Burst(wave, now, CRIT_TANS[level.random.nextInt(CRIT_TANS.length)]));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (syncLevel(minecraft) == null || BURSTS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(true);
        BURSTS.removeIf(burst -> now - burst.started >= SMALL_RING_TRAVEL_TICKS);
        if (BURSTS.isEmpty()) return;

        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = minecraft.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        Vec3 cameraRight = new Vec3(new Vector3f(1, 0, 0).rotate(event.getCamera().rotation()));
        Vec3 cameraUp = new Vec3(new Vector3f(0, 1, 0).rotate(event.getCamera().rotation()));
        for (Burst burst : BURSTS) {
            TerraArmorShockwavePayload wave = burst.wave;
            Vec3 origin = wave.origin().subtract(camera);
            Vec3 travel = wave.direction();
            float age = (float) Math.max(0, now - burst.started);
            Vec3 forward = travel.multiply(1, 0, 1).normalize();
            if (forward.lengthSqr() == 0) forward = new Vec3(0, 0, 1);
            Vec3 across = UP.cross(forward);
            Vec3 ringUp = travel.cross(across).normalize();
            double ringQuad = wave.width() * RING_SCALE * (32.0 / 24.0);
            double largeDistance = wave.range() * (wave.excavation() ? 0.85 : 1.5);
            double smallDistance = wave.range() * (wave.excavation() ? 0.68 : 1.0);
            ring(buffers, matrix, origin, travel.scale(largeDistance),
                    across, ringUp, ringQuad, age, LARGE_RING_TRAVEL_TICKS, 0.55f, burst.tint, wave.excavation());
            ring(buffers, matrix, origin, travel.scale(smallDistance),
                    across, ringUp, ringQuad * 0.66, age, SMALL_RING_TRAVEL_TICKS, 0.75f, burst.tint, wave.excavation());
            double flashWidth = wave.width() * FLASH_SCALE;
            flash(buffers, matrix, IMPACT, origin, cameraRight, cameraUp, flashWidth * 0.86, age, 6, burst.tint);
            Vec3 horizontalView = origin.multiply(1, 0, 1).normalize();
            double profile = Math.abs(horizontalView.dot(across));
            double sideTurn = Mth.clamp((profile - 0.5) / 0.5, 0, 1) * 0.7;
            for (int side = -1; side <= 1; side += 2) {
                Vec3 angle = wave.excavation() ? across.scale(side) : forward.yRot(side * SIDE_ANGLE);
                // Keep the placement fanned out while turning the art toward a broadside camera.
                Vec3 spriteAxis = forward.yRot(side * SIDE_ANGLE * (float) (1 - sideTurn));
                flash(buffers, matrix, SIDE_WIDE, origin.add(angle.scale(wave.width() * 0.34)),
                        spriteAxis, UP, flashWidth * 1.10, age - 0.5f, 5.5f, burst.tint);
                flash(buffers, matrix, SIDE_NARROW,
                        origin.add(angle.scale(wave.width() * 0.66)).add(0, 0.24, 0),
                        spriteAxis, UP, flashWidth, age - 1.6f, 5, burst.tint);
            }
        }
        buffers.endBatch(RING.layer);
        buffers.endBatch(IMPACT.layer);
        buffers.endBatch(SIDE_WIDE.layer);
        buffers.endBatch(SIDE_NARROW.layer);
    }

    private static ClientLevel syncLevel(Minecraft minecraft) {
        if (minecraft.level != level) {
            BURSTS.clear();
            level = minecraft.level;
        }
        return level;
    }

    private static void ring(MultiBufferSource buffers, Matrix4f matrix, Vec3 origin, Vec3 displacement, Vec3 across, Vec3 up,
                             double size, float age, float travelTicks, float opacity, int tint, boolean expands) {
        float progress = Math.min(age / travelTicks, 1);
        float fade = 1 - Mth.clamp((progress - RING_FADE_START) / (RING_FADE_END - RING_FADE_START), 0, 1);
        double scale = expands ? Mth.lerp(progress * (2 - progress), 0.24, 1.4) : 1;
        draw(buffers, matrix, RING, origin.add(displacement.scale(progress)),
                across, up, size * scale, progress, opacity * fade, tint);
    }

    private static void flash(MultiBufferSource buffers, Matrix4f matrix, Sprite sprite, Vec3 center,
                              Vec3 right, Vec3 up, double size, float age, float duration, int tint) {
        if (age < 0 || age >= duration) return;
        float progress = age / duration;
        draw(buffers, matrix, sprite, center, right, up, size, progress,
                1 - Mth.clamp((progress - 0.68f) / 0.32f, 0, 1), tint);
    }

    private static void draw(MultiBufferSource buffers, Matrix4f matrix, Sprite sprite, Vec3 center,
                             Vec3 right, Vec3 up, double size, float progress, float opacity, int tint) {
        int alpha = Math.round(opacity * 255);
        if (alpha <= 0) return;
        int frame = Math.min(sprite.frames - 1, (int) (progress * sprite.frames));
        float v0 = (frame + UV_INSET) / sprite.frames;
        float v1 = (frame + 1 - UV_INSET) / sprite.frames;
        Vec3 x = right.scale(size / 2);
        Vec3 y = up.scale(size / 2);
        var vertices = buffers.getBuffer(sprite.layer);
        int color = (alpha << 24) | tint;
        vertex(vertices, matrix, center.subtract(x).add(y), UV_INSET, v0, color);
        vertex(vertices, matrix, center.subtract(x).subtract(y), UV_INSET, v1, color);
        vertex(vertices, matrix, center.add(x).subtract(y), 1 - UV_INSET, v1, color);
        vertex(vertices, matrix, center.add(x).add(y), 1 - UV_INSET, v0, color);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 position,
                               float u, float v, int color) {
        vertices.addVertex(matrix, (float) position.x, (float) position.y, (float) position.z)
                .setUv(u, v).setColor(color);
    }
}
