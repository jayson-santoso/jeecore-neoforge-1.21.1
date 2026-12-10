package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.sonflowers.jeecore.core.client.LowerRimParticleMask;
import net.sonflowers.jeecore.gene.infernal.server.SmokeManager;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Renders client smoke-form particles until they expire or are cleared. */
public class SmokeRenderer {
    private static final List<SmokeParticle> SMOKE_PARTICLES = new ArrayList<>();
    private static final List<SparkParticle> SPARK_PARTICLES = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<UUID, Long> EFFECT_DISABLED_TIME = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_SPAWN_TICKS = new ConcurrentHashMap<>();
    private static long lastParticleTick = Long.MIN_VALUE;
    private static net.minecraft.client.multiplayer.ClientLevel particleLevel;

    private static class SmokeParticle {
        final UUID owner;
        double x, y, z, vx, vy, vz;
        int age, maxAge;
        float scale;
        float darkTone;

        SmokeParticle(UUID owner, Vec3 pos, Vec3 motion) {
            this.owner = owner;
            this.x = pos.x; this.y = pos.y; this.z = pos.z;
            this.vx = motion.x; this.vy = motion.y; this.vz = motion.z;
            this.maxAge = 35 + RANDOM.nextInt(25);
            this.scale = 0.15f + RANDOM.nextFloat() * 0.22f;
            this.darkTone = 0.05f + RANDOM.nextFloat() * 0.25f;
        }

        boolean tick() {
            x += vx; y += vy; z += vz;
            vx *= 0.95; vy *= 0.95; vz *= 0.95;
            return ++age < maxAge;
        }
    }

    private static class SparkParticle {
        final UUID owner;
        double x, y, z, vx, vy, vz;
        double prevX, prevY, prevZ;
        int age, maxAge;
        float size;
        int colorSet;
        final boolean originalFlame;
        final InfernalFlameShape flame = new InfernalFlameShape(RANDOM);

        SparkParticle(UUID owner, Vec3 pos, Vec3 motion) {
            this.owner = owner;
            this.x = this.prevX = pos.x;
            this.y = this.prevY = pos.y;
            this.z = this.prevZ = pos.z;
            this.vx = motion.x; this.vy = motion.y; this.vz = motion.z;
            this.maxAge = 20 + RANDOM.nextInt(16);
            this.size = 0.02f + RANDOM.nextFloat() * 0.015f;
            this.colorSet = RANDOM.nextInt(3);
            this.originalFlame = RANDOM.nextFloat() < 0.3f;
        }

        boolean tick() {
            prevX = x; prevY = y; prevZ = z;
            if (originalFlame) {
                x += vx; z += vz;
                vx *= 0.94; vz *= 0.94;
                return ++age < maxAge;
            }
            Vec3 drift = flame.turbulence(age, 0.01);
            vx += drift.x; vz += drift.z;
            y += drift.y;
            x += vx; z += vz;
            vx *= 0.94; vz *= 0.94;
            return ++age < maxAge;
        }
    }

    private static void ensureLevel() {
        var level = Minecraft.getInstance().level;
        if (particleLevel != level) {
            clearParticles();
            particleLevel = level;
            lastParticleTick = Long.MIN_VALUE;
        }
    }

    private static boolean beginSpawn(Player player) {
        ensureLevel();
        if (Minecraft.getInstance().isPaused()) return false;
        long tick = player.level().getGameTime();
        Long previous = LAST_SPAWN_TICKS.put(player.getUUID(), tick);
        return previous == null || previous != tick;
    }

    public static void spawnParticles(Player player) {
        if (!beginSpawn(player)) return;

        Vec3 center = player.position().add(0, player.getBbHeight() * 0.5, 0);
        double vX = player.getX() - player.xo;
        double vY = player.getY() - player.yo;
        double vZ = player.getZ() - player.zo;
        Vec3 visualVel = new Vec3(vX, vY, vZ);

        for (int i = 0; i < 6; i++) {
            Vec3 offset = new Vec3(
                    (RANDOM.nextDouble() - 0.5) * 1.6,
                    (RANDOM.nextDouble() - 0.5) * 1.5,
                    (RANDOM.nextDouble() - 0.5) * 1.6);
            Vec3 motion = new Vec3(
                    -visualVel.x * 0.25 + (RANDOM.nextDouble() - 0.5) * 0.05,
                    0.0,
                    -visualVel.z * 0.25 + (RANDOM.nextDouble() - 0.5) * 0.05);
            SMOKE_PARTICLES.add(new SmokeParticle(player.getUUID(), center.add(offset), motion));
        }

        // Spawn more sparks for jet stream effect.
        int sparkCount = RANDOM.nextFloat() < 0.5f ? 6 : 4;
        for (int i = 0; i < sparkCount; i++) {
            Vec3 spawnPos = center.add(
                    (RANDOM.nextDouble() - 0.5) * 1.3,
                    (RANDOM.nextDouble() - 0.5) * 1.0,
                    (RANDOM.nextDouble() - 0.5) * 1.3);
            Vec3 sparkMotion = new Vec3(
                    -visualVel.x * 0.4 + (RANDOM.nextDouble() - 0.5) * 0.15,
                    -visualVel.y * 0.4 + (RANDOM.nextDouble() - 0.5) * 0.05,
                    -visualVel.z * 0.4 + (RANDOM.nextDouble() - 0.5) * 0.15);
            SPARK_PARTICLES.add(new SparkParticle(player.getUUID(), spawnPos, sparkMotion));
        }
    }

    public static void render(PoseStack poseStack, Vec3 camera, float partialTick, Matrix4fc projection) {
        Minecraft mc = Minecraft.getInstance();
        Player localPlayer = mc.player;
        if (localPlayer == null || localPlayer.level() == null) return;

        ensureLevel();
        if (!Minecraft.getInstance().isPaused() && lastParticleTick != localPlayer.level().getGameTime()) {
            lastParticleTick = localPlayer.level().getGameTime();
            SMOKE_PARTICLES.removeIf(p -> !p.tick());
            SPARK_PARTICLES.removeIf(p -> !p.tick());
            LAST_SPAWN_TICKS.entrySet().removeIf(entry -> localPlayer.level().getGameTime() - entry.getValue() > 100);
        }


        if (!hasParticles()) return;

        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        UUID localSmoke = mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == localPlayer
                && SmokeManager.isSmoking(localPlayer.getUUID()) ? localPlayer.getUUID() : null;
        var mask = localSmoke == null ? null : new LowerRimParticleMask(mc.gameRenderer.getMainCamera(), projection);
        renderSmokeParticles(poseStack, camera, localSmoke, mask);
        renderSparkParticles(poseStack, camera, partialTick, localSmoke, mask);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void renderSmokeParticles(PoseStack poseStack, Vec3 camera,
                                             UUID localSmoke, LowerRimParticleMask mask) {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        Matrix4f matrix = poseStack.last().pose();
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        boolean isFirstPerson = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        Vector3f up = cam.getUpVector();
        Vector3f left = cam.getLeftVector();

        for (SmokeParticle p : SMOKE_PARTICLES) {
            double distSq = camera.distanceToSqr(p.x, p.y, p.z);
            boolean masked = p.owner.equals(localSmoke);
            if (!masked && isFirstPerson && distSq < 0.6) continue;
            float lifeFactor = 1.0f - ((float) p.age / p.maxAge);
            int colorVal = (int)(p.darkTone * 255 * lifeFactor);
            int alpha = (int)(lifeFactor * 180);
            float size = p.scale * (1.1f + (1.0f - lifeFactor) * 0.5f);
            if (masked && !mask.visible(p.x, p.y, p.z, size, size)) continue;
            drawQuad(buffer, matrix, (float)p.x, (float)p.y, (float)p.z, left, up, size, alpha, colorVal, colorVal, colorVal);
        }
        MeshData smokeData = buffer.build();
        if (smokeData != null) BufferUploader.drawWithShader(smokeData);
    }

    private static void renderSparkParticles(PoseStack poseStack, Vec3 camera, float partial,
                                             UUID localSmoke, LowerRimParticleMask mask) {
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        Matrix4f matrix = poseStack.last().pose();
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        boolean isFirstPerson = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        Vector3f up = cam.getUpVector();
        Vector3f left = cam.getLeftVector();

        for (SparkParticle p : SPARK_PARTICLES) {
            double distSq = camera.distanceToSqr(p.x, p.y, p.z);
            boolean masked = p.owner.equals(localSmoke);
            if (!masked && isFirstPerson && distSq < 0.25) continue;
            float lifeFactor = 1.0f - ((float) p.age / p.maxAge);
            int alpha = (int)(lifeFactor * 235);
            int[] color = getSparkColor(p.colorSet);
            if (p.originalFlame) {
                // Preserve the original fixed ember shape and its softer trailing copy.
                float trailSize = p.size * 0.8f;
                if (!masked || mask.visible(p.prevX, p.prevY, p.prevZ, trailSize * 3.5f, trailSize * 3.9f))
                    drawHorizontalRect(buffer, matrix, (float) p.prevX, (float) p.prevY, (float) p.prevZ,
                        left, up, trailSize, alpha / 2, color[0], color[1], color[2]);
                if (!masked || mask.visible(p.x, p.y, p.z, p.size * 3.5f, p.size * 3.9f))
                    drawHorizontalRect(buffer, matrix, (float) p.x, (float) p.y, (float) p.z,
                        left, up, p.size, alpha, color[0], color[1], color[2]);
                continue;
            }
            float flameSize = p.size * 2.5f;
            float x = (float) (p.prevX + (p.x - p.prevX) * partial);
            float y = (float) (p.prevY + (p.y - p.prevY) * partial);
            float z = (float) (p.prevZ + (p.z - p.prevZ) * partial);
            if (masked && !mask.visible(x, y, z, flameSize, flameSize * 2)) continue;
            p.flame.draw(buffer, matrix, x, y, z, left, up,
                    flameSize, p.age + partial, alpha, color[0], color[1], color[2]);
        }
        MeshData sparkData = buffer.build();
        if (sparkData != null) BufferUploader.drawWithShader(sparkData);
    }

    private static int[] getSparkColor(int colorSet) {
        return switch (colorSet) {
            case 1 -> new int[]{255, 230, 84};
            case 2 -> new int[]{255, 104, 16};
            default -> new int[]{255, 44, 8};
        };
    }

    private static void drawHorizontalRect(BufferBuilder b, Matrix4f m, float x, float y, float z,
                                           Vector3f l, Vector3f u, float s, int a, int r, int g, int bl) {
        // Create horizontal rectangle by scaling left vector more than up vector.
        float horizontalScale = s * 3.5f;
        float verticalScale = s * 0.4f;
        b.addVertex(m, x + (-l.x() - u.x()) * horizontalScale + (-u.x()) * verticalScale, 
                       y + (-l.y() - u.y()) * horizontalScale + (-u.y()) * verticalScale, 
                       z + (-l.z() - u.z()) * horizontalScale + (-u.z()) * verticalScale).setColor(r, g, bl, a);
        b.addVertex(m, x + (l.x() - u.x()) * horizontalScale + (-u.x()) * verticalScale, 
                       y + (l.y() - u.y()) * horizontalScale + (-u.y()) * verticalScale, 
                       z + (l.z() - u.z()) * horizontalScale + (-u.z()) * verticalScale).setColor(r, g, bl, a);
        b.addVertex(m, x + (l.x() + u.x()) * horizontalScale + (u.x()) * verticalScale, 
                       y + (l.y() + u.y()) * horizontalScale + (u.y()) * verticalScale, 
                       z + (l.z() + u.z()) * horizontalScale + (u.z()) * verticalScale).setColor(r, g, bl, a);
        b.addVertex(m, x + (-l.x() + u.x()) * horizontalScale + (u.x()) * verticalScale, 
                       y + (-l.y() + u.y()) * horizontalScale + (u.y()) * verticalScale, 
                       z + (-l.z() + u.z()) * horizontalScale + (u.z()) * verticalScale).setColor(r, g, bl, a);
    }

    private static void drawQuad(BufferBuilder b, Matrix4f m, float x, float y, float z,
                                  Vector3f l, Vector3f u, float s, int a, int r, int g, int bl) {
        b.addVertex(m, x + (-l.x() - u.x()) * s, y + (-l.y() - u.y()) * s, z + (-l.z() - u.z()) * s).setColor(r, g, bl, a);
        b.addVertex(m, x + (l.x() - u.x()) * s, y + (l.y() - u.y()) * s, z + (l.z() - u.z()) * s).setColor(r, g, bl, a);
        b.addVertex(m, x + (l.x() + u.x()) * s, y + (l.y() + u.y()) * s, z + (l.z() + u.z()) * s).setColor(r, g, bl, a);
        b.addVertex(m, x + (-l.x() + u.x()) * s, y + (-l.y() + u.y()) * s, z + (-l.z() + u.z()) * s).setColor(r, g, bl, a);
    }

    public static void clearParticles() {
        SMOKE_PARTICLES.clear();
        SPARK_PARTICLES.clear();
        EFFECT_DISABLED_TIME.clear();
        LAST_SPAWN_TICKS.clear();
    }

    public static boolean hasParticles() {
        return !SMOKE_PARTICLES.isEmpty() || !SPARK_PARTICLES.isEmpty();
    }
}
