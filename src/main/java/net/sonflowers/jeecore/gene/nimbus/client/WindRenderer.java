package net.sonflowers.jeecore.gene.nimbus.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.sonflowers.jeecore.gene.nimbus.NimbusParticles;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.sonflowers.jeecore.JeeCore;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;

/**
 * Renders transient client gust shells and ground particles from server release parameters.
 */
public class WindRenderer {
    private static final int LIFETIME = 16;
    private static final float HALF_ARC = (float) (Math.PI / 3);
    private static final int SLICES = 40;
    private static final ResourceLocation[] BAND_TEXTURES = {
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effect/nimbus_release_gust.png"),
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effect/nimbus_release_gust1.png")
    };
    private static final ResourceLocation RIM_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            JeeCore.MOD_ID, "textures/effect/nimbus_release_gust_ring.png");
    private record Sprite(Vec3 center, Vec3 right, Vec3 up, double halfSize, double rotation,
                          ResourceLocation texture, int frame, int rows, float opacity) {}

    public static final class ActiveBurst {
        public final Vec3 pos, direction;
        public final float radius, charge;
        public final long startTime;
        ActiveBurst(Vec3 pos, Vec3 direction, float radius, float charge, long startTime) {
            this.pos = pos;
            this.direction = direction.normalize();
            this.radius = radius;
            this.charge = Mth.clamp(charge, 0, 1);
            this.startTime = startTime;
        }
    }
    public static final List<ActiveBurst> BURSTS = new ArrayList<>();
    public static float screenShakeIntensity;
    private static ClientLevel level;

    public static void prune() {
        ClientLevel current = Minecraft.getInstance().level;
        if (level != current) { BURSTS.clear(); level = current; }
        if (current != null) BURSTS.removeIf(burst -> current.getGameTime() - burst.startTime >= LIFETIME);
    }

    public static void trigger(Vec3 pos, Vec3 direction, float radius, float charge) {
        prune();
        if (level == null) return;
        BURSTS.add(new ActiveBurst(pos, direction, radius, charge, level.getGameTime()));
        spawnGroundClouds(pos, direction.normalize(), Mth.clamp(charge, 0, 1));
        var player = Minecraft.getInstance().player;
        if (player != null) {
            float proximity = Mth.clamp(1 - (float) player.getBoundingBox().getCenter().distanceTo(pos) / 4, 0, 1);
            screenShakeIntensity = Math.max(screenShakeIntensity,
                    (0.24f + Mth.clamp(charge, 0, 1) * 0.22f) * proximity);
        }
    }

    private static void spawnGroundClouds(Vec3 origin, Vec3 axis, float charge) {
        Vec3 right = axis.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(axis).normalize();
        int count = 8 + (int) (charge * 6);
        for (int i = 0; i < count; i++) {
            // Sample the forward fan, then find a real floor instead of emitting in midair.
            float angle = (level.random.nextFloat() - 0.5f) * HALF_ARC * 1.5f;
            Vec3 flow = axis.scale(Mth.cos(angle)).add(right.scale(Mth.sin(angle)))
                    .add(up.scale(0.12 + level.random.nextDouble() * 0.18)).normalize();
            Vec3 sample = origin.add(flow.scale(0.5 + level.random.nextDouble() * 2));
            var hit = level.clip(new ClipContext(sample.add(0, 0.5, 0), sample.add(0, -4, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, Minecraft.getInstance().player));
            if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != net.minecraft.core.Direction.UP) continue;
            Vec3 point = hit.getLocation().add(0, 0.06, 0);
            Vec3 velocity = flow.scale(0.65 + charge * 0.45 + level.random.nextDouble() * 0.2);
            level.addParticle(NimbusParticles.HOVER_CLOUD.get(), point.x, point.y, point.z, velocity.x, velocity.y, velocity.z);
        }
    }

    public static void render(ActiveBurst burst, BufferBuilder buffer, Matrix4f matrix, double now) {
        float age = (float) (now - burst.startTime);
        if (age < 0 || age >= LIFETIME) return;
        Vec3 axis = burst.direction;
        Vec3 right = axis.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(axis).normalize();
        float charge = burst.charge;
        float progress = Mth.clamp(age / 12, 0, 1);
        float radius = burst.radius * (1 - (1 - progress) * (1 - progress));
        float fade = (1 - progress) * Math.min(age * 2, 1);

        // A translucent spherical cap follows the complete gameplay cone, including above/below the
        // aim.
        for (int ring = 0; ring < 6; ring++) {
            float inner = HALF_ARC * ring / 6;
            float outer = HALF_ARC * (ring + 1) / 6;
            for (int slice = 0; slice < SLICES; slice++) {
                float a = Mth.TWO_PI * slice / SLICES;
                float b = Mth.TWO_PI * (slice + 1) / SLICES;
                float ripple = 0.85f + 0.15f * Mth.sin(a * 5 - age * 1.7f + ring);
                int alpha = (int) ((12 + 20 * charge) * fade * (1 - ring / 7f) * ripple);
                quad(buffer, matrix, burst, axis, right, up, radius, inner, outer, a, b, alpha);
            }
        }

        // Narrow meridians make the depth and spherical curvature legible from the caster's view.
        int streaks = 5 + (int) charge;
        for (int streak = 0; streak < streaks; streak++) {
            float azimuth = Mth.TWO_PI * streak / streaks + age * 0.08f;
            for (int segment = 0; segment < 8; segment++) {
                float inner = HALF_ARC * segment / 8;
                float outer = HALF_ARC * (segment + 1) / 8;
                int alpha = (int) ((60 + 70 * charge) * fade * Mth.sin((segment + 0.5f) / 8 * Mth.PI));
                quad(buffer, matrix, burst, axis, right, up, radius, inner, outer,
                        azimuth - streakWidth(streak), azimuth + streakWidth(streak), alpha);
            }
        }

    }

    /** Separate textured pass, called only after the shared untextured beam mesh is flushed. */
    public static void renderSprites(Matrix4f matrix, Vec3 camera, double now) {
        List<Sprite> sprites = new ArrayList<>();
        for (ActiveBurst burst : BURSTS) {
            double age = now - burst.startTime;
            if (age <= 0 || age >= LIFETIME || !burst.pos.closerThan(camera, 130)) continue;
            Vec3 axis = burst.direction;
            Vec3 right = axis.cross(new Vec3(0, 1, 0));
            right = right.lengthSqr() < .001 ? new Vec3(1, 0, 0) : right.normalize();
            Vec3 up = right.cross(axis).normalize();
            double progress = Math.clamp(age / 12, 0, 1);
            double radius = burst.radius * (1 - (1 - progress) * (1 - progress));
            // A small overshoot settles quickly; the overall expansion still eases outward.
            double entry = Math.clamp(age / 3, 0, 1) - 1;
            double bounce = 1 + 2.2 * entry * entry * entry + 1.2 * entry * entry;
            int bands = 2 + (int)(burst.charge * 2);
            for (int band = 0; band < bands; band++) {
                double polar = HALF_ARC * (band + 1) / (bands + 1);
                double rotation = band * 1.7 + age * (.10 + band * .018) * (band % 2 == 0 ? 1 : -1);
                // Advance each sheet once, with a slight phase difference between layers.
                double animationAge = age + band * .18;
                double duration = 12 / 1.10;
                double fadeStart = duration * 8 / 9 - .25;
                float fade = (float)((1 - smooth((animationAge - fadeStart) / (LIFETIME - fadeStart)))
                        * smooth(age / 1.5));
                int frame = Math.clamp((int)(animationAge / duration * 9), 0, 8);
                sprites.add(new Sprite(burst.pos.add(axis.scale(radius * Math.cos(polar))), right, up,
                        radius * Math.sin(polar) * bounce, rotation, BAND_TEXTURES[band % 2], frame, 9,
                        fade * (.55f + .35f * burst.charge)));
            }
            int echoes = 1 + (int)burst.charge;
            for (int echo = 0; echo < echoes; echo++) {
                double travel = (age - 2 - echo * 2) / 5;
                if (travel <= 0 || travel >= 1) continue;
                double echoRadius = burst.radius * travel;
                sprites.add(new Sprite(burst.pos.add(axis.scale(echoRadius * Math.cos(HALF_ARC))), right, up,
                        echoRadius * Math.sin(HALF_ARC), echo * 1.4 + age * .07,
                        RIM_TEXTURE, 0, 1, (float)(Math.sin(travel * Math.PI) * (1 - echo * .2)
                        * (.30 + .20 * burst.charge))));
            }
        }
        if (sprites.isEmpty()) return;
        sprites.sort(Comparator.comparingDouble((Sprite s) -> s.center.distanceToSqr(camera)).reversed());
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(NimbusGustRingShader::get);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        try {
            for (Sprite sprite : sprites) {
                if (sprite.opacity <= 0 || sprite.halfSize <= 0) continue;
                RenderSystem.setShaderTexture(0, sprite.texture);
                Minecraft.getInstance().getTextureManager().getTexture(sprite.texture).setFilter(false, false);
                double c = Math.cos(sprite.rotation), s = Math.sin(sprite.rotation);
                Vec3 across = sprite.right.scale(c).add(sprite.up.scale(s)).scale(sprite.halfSize);
                Vec3 along = sprite.up.scale(c).subtract(sprite.right.scale(s)).scale(sprite.halfSize);
                // Half-texel inset prevents neighboring animation rows bleeding into the ring.
                float v0 = (sprite.frame + .5f / 64) / sprite.rows;
                float v1 = (sprite.frame + 1 - .5f / 64) / sprite.rows;
                int alpha = (int)(255 * sprite.opacity);
                BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                spriteVertex(b, matrix, sprite.center.subtract(across).add(along), .5f / 64, v0, alpha);
                spriteVertex(b, matrix, sprite.center.add(across).add(along), 1 - .5f / 64, v0, alpha);
                spriteVertex(b, matrix, sprite.center.add(across).subtract(along), 1 - .5f / 64, v1, alpha);
                spriteVertex(b, matrix, sprite.center.subtract(across).subtract(along), .5f / 64, v1, alpha);
                BufferUploader.drawWithShader(b.buildOrThrow());
            }
        } finally {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        }
    }

    private static double smooth(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static void spriteVertex(BufferBuilder buffer, Matrix4f matrix, Vec3 point, float u, float v, int alpha) {
        buffer.addVertex(matrix, (float)point.x, (float)point.y, (float)point.z)
                .setUv(u, v).setColor(255, 255, 255, alpha);
    }

    private static float streakWidth(int streak) {
        return 0.005f + 0.006f * (0.5f + 0.5f * Mth.sin(streak * 2.4f));
    }

    private static void quad(BufferBuilder buffer, Matrix4f matrix, ActiveBurst burst,
                             Vec3 axis, Vec3 right, Vec3 up, float radius,
                             float inner, float outer, float a, float b, int alpha) {
        if (alpha <= 0 || radius <= 0) return;
        vertex(buffer, matrix, burst.pos, axis, right, up, radius, inner, a, alpha);
        vertex(buffer, matrix, burst.pos, axis, right, up, radius, outer, a, alpha);
        vertex(buffer, matrix, burst.pos, axis, right, up, radius, outer, b, alpha);
        vertex(buffer, matrix, burst.pos, axis, right, up, radius, inner, b, alpha);
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, Vec3 origin, Vec3 axis, Vec3 right, Vec3 up,
                               float radius, float polar, float azimuth, int alpha) {
        Vec3 point = origin.add(axis.scale(radius * Mth.cos(polar)))
                .add(right.scale(radius * Mth.sin(polar) * Mth.cos(azimuth)))
                .add(up.scale(radius * Mth.sin(polar) * Mth.sin(azimuth)));
        buffer.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z).setColor(225, 247, 255, alpha);
    }
}
