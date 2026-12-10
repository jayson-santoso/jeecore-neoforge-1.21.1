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
public final class RageUppercutRenderer {
    private static final int FRAMES = 5;
    private static final int TICKS_PER_FRAME = 2;
    private static final int LIFETIME = FRAMES * TICKS_PER_FRAME;
    private static final int SIDES = 20;
    private static final double SPRITE_SIZE = 4.6;
    private static final RenderType HALO = RenderType.create("infernal_rage_uppercut_glow",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final ArrayDeque<Glow> GLOWS = new ArrayDeque<>();
    private static final RenderType[] SPRITES = {spriteLayer(0), spriteLayer(1), spriteLayer(2)};
    private static ClientLevel level;

    private record Glow(Vec3 feet, long started, int variant, boolean mirrored) {}

    private RageUppercutRenderer() {}

    private static RenderType spriteLayer(int variant) {
        return RenderType.create("infernal_uppercut_" + variant, DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                                JeeCore.MOD_ID, "textures/entity/infernal/uppercut/uppercut_" + variant + ".png"), false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    public static void spawn(Vec3 feet) {
        syncLevel(Minecraft.getInstance().level);
        if (level == null) return;
        if (GLOWS.size() >= 32) GLOWS.removeFirst();
        GLOWS.addLast(new Glow(feet, level.getGameTime(), level.random.nextInt(SPRITES.length), level.random.nextBoolean()));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        syncLevel(mc.level);
        if (level == null || GLOWS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        GLOWS.removeIf(glow -> now - glow.started() >= Math.max(LIFETIME, RageFlameGeyser.LIFETIME));
        if (GLOWS.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        Vec3 right = new Vec3(event.getCamera().getLeftVector()).scale(-1);
        Vec3 up = new Vec3(event.getCamera().getUpVector());
        Vec3 towardCamera = right.cross(up).normalize();
        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        var fireQuads = RageFlameGeyser.fireQuads(mc);
        VertexConsumer fire = buffers.getBuffer(RageFlameGeyser.LAYER);
        for (Glow glow : GLOWS) {
            Vec3 base = glow.feet().subtract(camera);
            float age = (float) (now - glow.started());
            if (age >= RageFlameGeyser.LIFETIME) continue;
            if (mc.options.getCameraType().isFirstPerson() && base.lengthSqr() < 1) continue;
            RageFlameGeyser.render(fire, matrix, base, age, fireQuads);
        }
        buffers.endBatch(RageFlameGeyser.LAYER);

        VertexConsumer vertices = buffers.getBuffer(HALO);
        for (Glow glow : GLOWS) {
            float age = (float) (now - glow.started());
            float heat = Mth.clamp(1 - Math.abs(age - 3) / 4, 0, 1);
            Vec3 base = glow.feet().subtract(camera);
            if (heat <= 0 || (mc.options.getCameraType().isFirstPerson() && base.lengthSqr() < 1)) continue;
            Vec3 origin = uppercutOrigin(base, right, towardCamera, glow.mirrored());
            drawHalo(vertices, matrix, origin.add(up.scale(0.6 + 0.18 * age)),
                    right.scale(1.08), up.scale(1.35), heat);
        }
        buffers.endBatch(HALO);

        // Use alpha blending for the sheet so the final soot pixels remain dark.
        for (int variant = 0; variant < SPRITES.length; variant++) {
            RenderType sprite = SPRITES[variant];
            VertexConsumer sprites = buffers.getBuffer(sprite);
            for (Glow glow : GLOWS) {
                if (glow.variant() != variant || now - glow.started() >= LIFETIME) continue;
                Vec3 base = glow.feet().subtract(camera);
                if (mc.options.getCameraType().isFirstPerson() && base.lengthSqr() < 1) continue;
                Vec3 origin = uppercutOrigin(base, right, towardCamera, glow.mirrored());
                drawSprite(sprites, matrix, origin, right, up, (float) (now - glow.started()), glow.mirrored());
            }
            buffers.endBatch(sprite);
        }
    }

    private static Vec3 uppercutOrigin(Vec3 feet, Vec3 right, Vec3 towardCamera, boolean mirrored) {
        // Move the arc beside the geyser and in front of its fire planes, even at steep camera angles.
        double depth = -feet.dot(towardCamera);
        double offset = Mth.clamp(depth - 0.35, 0, 1.65);
        return feet.add(right.scale(mirrored ? 0.82 : -0.82)).add(towardCamera.scale(offset));
    }

    private static void drawSprite(VertexConsumer vertices, Matrix4f matrix, Vec3 feet, Vec3 right,
                                   Vec3 up, float age, boolean mirrored) {
        int frame = Mth.clamp(Mth.floor(age / TICKS_PER_FRAME), 0, FRAMES - 1);
        float inset = 0.5f / 64;
        float leftU = mirrored ? 1 - inset : inset;
        float rightU = 1 - leftU;
        float topV = (frame + inset) / FRAMES;
        float bottomV = (frame + 1 - inset) / FRAMES;
        int alpha = Math.round(255 * Mth.clamp((LIFETIME - age) / 2, 0, 1));
        Vec3 across = right.scale(SPRITE_SIZE * 0.5);
        Vec3 bottom = feet.add(0, -0.32, 0);
        Vec3 top = bottom.add(up.scale(SPRITE_SIZE));
        spriteVertex(vertices, matrix, top.subtract(across), leftU, topV, alpha);
        spriteVertex(vertices, matrix, bottom.subtract(across), leftU, bottomV, alpha);
        spriteVertex(vertices, matrix, bottom.add(across), rightU, bottomV, alpha);
        spriteVertex(vertices, matrix, top.add(across), rightU, topV, alpha);
    }

    private static void spriteVertex(VertexConsumer vertices, Matrix4f matrix, Vec3 pos, float u, float v, int alpha) {
        vertices.addVertex(matrix, (float) pos.x, (float) pos.y, (float) pos.z)
                .setUv(u, v).setColor(255, 255, 255, alpha);
    }

    private static void drawHalo(VertexConsumer vertices, Matrix4f matrix, Vec3 center, Vec3 right, Vec3 up, float heat) {
        Vec3 last = right;
        for (int side = 1; side <= SIDES; side++) {
            float angle = side * Mth.TWO_PI / SIDES;
            Vec3 next = right.scale(Mth.cos(angle)).add(up.scale(Mth.sin(angle)));
            vertex(vertices, matrix, center, 205, Math.round(108 * heat));
            vertex(vertices, matrix, center.add(last), 88, 0);
            vertex(vertices, matrix, center.add(next), 88, 0);
            last = next;
        }
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 pos, int green, int alpha) {
        vertices.addVertex(matrix, (float) pos.x, (float) pos.y, (float) pos.z).setColor(255, green, 52, alpha);
    }

    private static void syncLevel(ClientLevel current) {
        if (current != level) {
            GLOWS.clear();
            level = current;
        }
    }
}
