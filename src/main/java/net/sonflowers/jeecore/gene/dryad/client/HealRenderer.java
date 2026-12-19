package net.sonflowers.jeecore.gene.dryad.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.DryadFruitParticles;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Renders active healing auras and retains client fade-out state for auras that end.
 */
public class HealRenderer {
    private static final float EXIT_TRANSITION_TICKS = 10.0f;
    private static final float SPAWN_TRANSITION_TICKS = 10.0f / DryadFruitParticles.AURA_SPAWN_SPEED;
    private static final ResourceLocation INNER_RING_TEXTURE = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effects/dryad_heal_ring_0.png");
    private static final ResourceLocation MAIN_RING_TEXTURE = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effects/dryad_heal_ring_1.png");
    private static final ResourceLocation COLUMN_TEXTURE = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effects/dryad_heal_column.png");
    private static final ResourceLocation MOTE_TEXTURE = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/effects/dryad_heal_motes.png");
    private static final int MOTE_VARIANTS = 4;
    private static final int MOTE_FRAMES = 6;
    private static final int MOTE_FRAME_SIZE = 16;
    private static final double MOTES_PER_TICK = 1.26;
    private static final int COLUMN_SIDES = 8;
    private static final int COLUMN_FRAMES = 32;
    private static final int COLUMN_FRAME_HEIGHT = 38;
    private static final double COLUMN_FRAME_TICKS = 2.0;
    private static final float COLUMN_HEIGHT = 3.8f;

    public enum DecalLayer {
        INNER(INNER_RING_TEXTURE),
        MAIN(MAIN_RING_TEXTURE);

        private final ResourceLocation texture;

        DecalLayer(ResourceLocation texture) {
            this.texture = texture;
        }

        public ResourceLocation texture() {
            return texture;
        }
    }
    private static final Map<BlockPos, Long> ENDING_AURAS = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<BlockPos, MoteField> MOTE_FIELDS = new HashMap<>();

    public static void startEndAnimations(Map<BlockPos, Long> zones, long gameTime) {
        for (BlockPos pos : zones.keySet()) {
            startEndAnimation(pos, gameTime);
        }
    }

    public static void startEndAnimation(BlockPos pos, long gameTime) {
        ENDING_AURAS.put(pos, gameTime);
    }

    public static void cancelEndAnimation(BlockPos pos) {
        ENDING_AURAS.remove(pos);
    }

    public static boolean hasEndingAuras() {
        return !ENDING_AURAS.isEmpty();
    }

    public static ResourceLocation getColumnTexture() {
        return COLUMN_TEXTURE;
    }

    public static void renderAuraColumns(Map<BlockPos, Long> zones, BufferBuilder buffer, Matrix4f matrix,
                                         Vec3 camera, double gameTime) {
        for (var entry : zones.entrySet()) {
            Vec3 pos = Vec3.atBottomCenterOf(entry.getKey());
            if (pos.closerThan(camera, 130.0)) {
                float progress = (float) ((gameTime - entry.getValue()) / SPAWN_TRANSITION_TICKS);
                renderAuraColumn(pos, gameTime, easeOut(progress), 1, false, buffer, matrix);
            }
        }
        for (var entry : ENDING_AURAS.entrySet()) {
            Vec3 pos = Vec3.atBottomCenterOf(entry.getKey());
            float fade = (float) (1 - (gameTime - entry.getValue()) / EXIT_TRANSITION_TICKS);
            if (fade > 0 && pos.closerThan(camera, 130.0)) {
                renderAuraColumn(pos, gameTime, easeOut(fade), fade, true, buffer, matrix);
            }
        }
    }

    public static void renderEndingAuraDecals(BufferBuilder buffer, Matrix4f matrix, Vec3 camera, double gameTime, DecalLayer layer) {
        for (Map.Entry<BlockPos, Long> entry : ENDING_AURAS.entrySet()) {
            float progress = (float) ((gameTime - entry.getValue()) / EXIT_TRANSITION_TICKS);
            if (progress >= 1.0f) {
                continue;
            }

            Vec3 visualPos = new Vec3(entry.getKey().getX() + 0.5, entry.getKey().getY(), entry.getKey().getZ() + 0.5);
            if (visualPos.closerThan(camera, 130.0)) {
                float fade = 1.0f - progress;
                renderHealAuraDecals(visualPos, gameTime, easeOut(fade), fade, true, buffer, matrix, layer);
            }
        }
    }

    public static void renderHealAuraDecals(Vec3 pos, long spawnTime, BufferBuilder buffer, Matrix4f matrix, double gameTime, DecalLayer layer) {
        float spawnProgress = Math.min((float) ((gameTime - spawnTime) / SPAWN_TRANSITION_TICKS), 1.0f);
        renderHealAuraDecals(pos, gameTime, easeOut(spawnProgress), 1.0f, false, buffer, matrix, layer);
    }

    public static ResourceLocation getMoteTexture() {
        return MOTE_TEXTURE;
    }

    /** Collect every aura's sprite motes into the shared additive textured pass. */
    public static void renderAuraMotes(Map<BlockPos, Long> zones, BufferBuilder buffer, Matrix4f matrix,
                                       Vec3 camera, double gameTime) {
        for (var entry : zones.entrySet()) {
            BlockPos key = entry.getKey();
            Vec3 center = Vec3.atBottomCenterOf(key);
            if (!center.closerThan(camera, 130.0)) {
                MOTE_FIELDS.remove(key);
                continue;
            }
            long spawnTime = entry.getValue();
            MoteField field = MOTE_FIELDS.get(key);
            if (field == null || field.spawnTime != spawnTime || gameTime < field.lastTime) {
                field = new MoteField(spawnTime, gameTime);
                MOTE_FIELDS.put(key, field);
            }
            double elapsed = Math.min(3.0, Math.max(0.0, gameTime - field.lastTime));
            field.lastTime = gameTime;
            float progress = (float) ((gameTime - spawnTime) / SPAWN_TRANSITION_TICKS);
            float scale = easeOut(progress);
            if (scale > 0.95f) {
                // Keep the original 60 FPS emission density, regardless of actual frame rate.
                field.emission += elapsed * MOTES_PER_TICK;
                while (field.emission >= 1) {
                    field.emission--;
                    spawnMote(field, center, auraRadius(gameTime, scale, 1, false) * 1.12f, gameTime);
                }
            }
            renderMotes(field, buffer, matrix, camera, gameTime, 1);
        }

        Iterator<Map.Entry<BlockPos, Long>> iterator = ENDING_AURAS.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            float fade = (float) (1 - (gameTime - entry.getValue()) / EXIT_TRANSITION_TICKS);
            if (fade <= 0) {
                iterator.remove();
                MOTE_FIELDS.remove(entry.getKey());
                continue;
            }
            MoteField field = MOTE_FIELDS.get(entry.getKey());
            if (field != null && Vec3.atBottomCenterOf(entry.getKey()).closerThan(camera, 130.0)) {
                renderMotes(field, buffer, matrix, camera, gameTime, Math.min(1, fade));
            }
        }
        MOTE_FIELDS.keySet().removeIf(pos -> !zones.containsKey(pos) && !ENDING_AURAS.containsKey(pos));
    }

    private static float auraRadius(double gameTime, float scale, float alphaScale, boolean ending) {
        float dynamicScale = ending ? (1.0f + (1.0f - alphaScale) * 0.2f) : (1.0f + (float) Math.sin(gameTime * 0.08) * 0.018f);
        return 3.85f * scale * dynamicScale;
    }

    private static void renderAuraColumn(Vec3 pos, double gameTime, float scale, float alphaScale, boolean ending,
                                         BufferBuilder buffer, Matrix4f matrix) {
        float radius = auraRadius(gameTime, scale, alphaScale, ending);
        float exitLift = ending ? (1.0f - alphaScale) * 0.35f : 0;
        drawColumnPanels(buffer, matrix, pos, (float) pos.y + 0.08f + exitLift,
                radius * 1.14f, COLUMN_HEIGHT * alphaScale, (int) (62 * alphaScale), gameTime);
    }

    private static void renderHealAuraDecals(Vec3 pos, double gameTime, float scale, float alphaScale, boolean ending,
                                             BufferBuilder buffer, Matrix4f matrix, DecalLayer layer) {
        float baseRadius = 3.85f * scale;
        float yBase = (float) pos.y + 0.096f;
        float exitLift = ending ? (1.0f - alphaScale) * 0.35f : 0.0f;
        float dynamicScale = ending ? (1.0f + (1.0f - alphaScale) * 0.2f) : 1.0f;
        float pulse = 1.0f + (float) Math.sin(gameTime * 0.18) * 0.055f;
        float slowMainPulse = 1.0f + (float) Math.sin(gameTime * 0.075) * 0.04f;
        float mainWobble = (float) Math.sin(gameTime * 0.04) * 0.012f;
        float radius = baseRadius * dynamicScale;

        if (layer == DecalLayer.INNER) {
            drawDecalLayer(buffer, matrix, pos, yBase + exitLift, radius * 2.18f * pulse, 255, 244, 112, (int) (54 * alphaScale));
            drawDecalLayer(buffer, matrix, pos, yBase + 0.018f + mainWobble + exitLift, radius * 1.82f * slowMainPulse, 255, 252, 210, (int) (185 * alphaScale));
        } else {
            drawDecalLayer(buffer, matrix, pos, yBase + 0.032f + mainWobble + exitLift, radius * 2.42f * slowMainPulse, 255, 248, 178, (int) (150 * alphaScale));
        }
    }

    private static void drawDecalLayer(BufferBuilder buffer, Matrix4f matrix, Vec3 pos, float y, float diameter,
                                       int r, int g, int b, int alpha) {
        if (diameter <= 0.05f || alpha <= 0) return;
        float half = diameter * 0.5f;
        drawTexturedGroundQuad(buffer, matrix, pos, y, half, r, g, b, alpha);
    }

    private static void drawTexturedGroundQuad(BufferBuilder buffer, Matrix4f matrix, Vec3 pos, float y, float halfSize,
                                               int r, int g, int b, int alpha) {
        buffer.addVertex(matrix, (float) pos.x - halfSize, y, (float) pos.z - halfSize).setUv(0.0f, 0.0f).setColor(r, g, b, alpha);
        buffer.addVertex(matrix, (float) pos.x - halfSize, y, (float) pos.z + halfSize).setUv(0.0f, 1.0f).setColor(r, g, b, alpha);
        buffer.addVertex(matrix, (float) pos.x + halfSize, y, (float) pos.z + halfSize).setUv(1.0f, 1.0f).setColor(r, g, b, alpha);
        buffer.addVertex(matrix, (float) pos.x + halfSize, y, (float) pos.z - halfSize).setUv(1.0f, 0.0f).setColor(r, g, b, alpha);
    }

    private static void drawColumnPanels(BufferBuilder buffer, Matrix4f matrix, Vec3 pos, float y,
                                         float radius, float height, int alpha, double gameTime) {
        if (radius <= 0.05f || height <= 0.05f || alpha <= 0) return;
        float pulse = 1.0f + (float) Math.sin(gameTime * 0.16) * 0.025f;
        float r = radius * pulse;
        int frame = Math.floorMod((long) Math.floor(gameTime / COLUMN_FRAME_TICKS), COLUMN_FRAMES);
        float inset = 0.5f / COLUMN_FRAME_HEIGHT;
        float topV = (frame + inset) / COLUMN_FRAMES;
        float bottomV = (frame + 1 - inset) / COLUMN_FRAMES;
        double angleStep = 2.0 * Math.PI / COLUMN_SIDES;
        for (int i = 0; i < COLUMN_SIDES; i++) {
            double angle1 = (i + 0.5) * angleStep;
            double angle2 = (i + 1.5) * angleStep;
            float x1 = (float) Math.cos(angle1) * r;
            float z1 = (float) Math.sin(angle1) * r;
            float x2 = (float) Math.cos(angle2) * r;
            float z2 = (float) Math.sin(angle2) * r;

            // Alternate the sprite's facing so adjoining panel edges always match.
            float u0 = i % 2;
            float u1 = 1 - u0;
            buffer.addVertex(matrix, (float) pos.x + x1, y, (float) pos.z + z1).setUv(u0, bottomV).setColor(255, 255, 255, alpha);
            buffer.addVertex(matrix, (float) pos.x + x2, y, (float) pos.z + z2).setUv(u1, bottomV).setColor(255, 255, 255, alpha);
            buffer.addVertex(matrix, (float) pos.x + x2, y + height, (float) pos.z + z2).setUv(u1, topV).setColor(255, 255, 255, alpha);
            buffer.addVertex(matrix, (float) pos.x + x1, y + height, (float) pos.z + z1).setUv(u0, topV).setColor(255, 255, 255, alpha);
        }
    }

    private static void spawnMote(MoteField field, Vec3 center, float radius, double gameTime) {
        double angle = RANDOM.nextDouble() * Math.PI * 2.0;
        double distance = Math.sqrt(RANDOM.nextDouble()) * radius;
        Vec3 origin = center.add(Math.cos(angle) * distance, 0.13 + RANDOM.nextDouble() * 0.18,
                Math.sin(angle) * distance);
        Vec3 velocity = new Vec3(
                (RANDOM.nextDouble() - 0.5) * 0.032,
                0.016 + RANDOM.nextDouble() * 0.016,
                (RANDOM.nextDouble() - 0.5) * 0.032);
        // The art occupies only a few pixels of each 16x16 frame, so its visible core
        // is about 0.06 blocks wide even though the full quad is a little larger.
        float halfSize = 0.11f + RANDOM.nextFloat() * 0.04f;
        double roll = RANDOM.nextDouble() * Math.PI * 2;
        double spin = (RANDOM.nextBoolean() ? 1 : -1) * (0.09 + RANDOM.nextDouble() * 0.10);
        field.motes.add(new HealMote(origin, velocity, gameTime, 24 + RANDOM.nextInt(18),
                halfSize, RANDOM.nextInt(MOTE_VARIANTS), roll, spin));
    }

    private static void renderMotes(MoteField field, BufferBuilder buffer, Matrix4f matrix,
                                    Vec3 camera, double gameTime, float alphaScale) {
        Iterator<HealMote> iterator = field.motes.iterator();
        while (iterator.hasNext()) {
            HealMote mote = iterator.next();
            double age = gameTime - mote.startTime;
            if (age < 0 || age >= mote.maxAge) {
                iterator.remove();
                continue;
            }
            float progress = (float) (age / mote.maxAge);
            // Analytic version of the original 60 FPS drift and upward acceleration.
            // It rises at the same pace even when multiple zones are rendered or FPS changes.
            double steps = age * 3;
            double retention = 0.965;
            double travel = (1 - Math.pow(retention, steps)) / (1 - retention);
            double terminalY = 0.0012 / (1 - retention);
            Vec3 pos = mote.origin.add(mote.velocity.x * travel,
                    (mote.velocity.y - terminalY) * travel + terminalY * steps,
                    mote.velocity.z * travel);
            int frame = Math.min(MOTE_FRAMES - 1, (int) (progress * 5.25f));
            float glow = smoothstep(0, 0.12f, progress);
            float fade = 1 - smoothstep(0.35f, 0.96f, progress);
            float flicker = 0.5f + 0.5f * (float) Math.sin(age * 1.35 + mote.roll);
            float glint = flicker * flicker * flicker;
            int alpha = (int) (255 * glow * fade * (0.63f + 0.37f * glint) * alphaScale);
            if (alpha > 0) {
                drawMote(buffer, matrix, pos, camera, mote.halfSize * (1 + 0.13f * glint), mote.variant, frame,
                        mote.roll + age * mote.spin, alpha);
            }
        }
    }

    private static float smoothstep(float start, float end, float value) {
        float t = Math.max(0, Math.min(1, (value - start) / (end - start)));
        return t * t * (3 - 2 * t);
    }

    private static void drawMote(VertexConsumer buffer, Matrix4f matrix, Vec3 pos, Vec3 camera,
                                 float halfSize, int variant, int frame, double roll, int alpha) {
        Vec3 toCamera = camera.subtract(pos).normalize();
        Vec3 right = toCamera.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 0.001 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 up = right.cross(toCamera).normalize();
        if (up.lengthSqr() < 0.001) up = new Vec3(0, 1, 0);
        double cosine = Math.cos(roll), sine = Math.sin(roll);
        Vec3 x = right.scale(cosine).add(up.scale(sine)).scale(halfSize);
        Vec3 y = up.scale(cosine).subtract(right.scale(sine)).scale(halfSize);

        float inset = 0.5f / MOTE_FRAME_SIZE;
        float u0 = (variant + inset) / MOTE_VARIANTS;
        float u1 = (variant + 1 - inset) / MOTE_VARIANTS;
        float v0 = (frame + inset) / MOTE_FRAMES;
        float v1 = (frame + 1 - inset) / MOTE_FRAMES;
        moteVertex(buffer, matrix, pos.subtract(x).subtract(y), u0, v1, alpha);
        moteVertex(buffer, matrix, pos.add(x).subtract(y), u1, v1, alpha);
        moteVertex(buffer, matrix, pos.add(x).add(y), u1, v0, alpha);
        moteVertex(buffer, matrix, pos.subtract(x).add(y), u0, v0, alpha);
    }

    private static void moteVertex(VertexConsumer buffer, Matrix4f matrix, Vec3 pos, float u, float v, int alpha) {
        buffer.addVertex(matrix, (float) pos.x, (float) pos.y, (float) pos.z)
                .setUv(u, v).setColor(255, 255, 255, alpha);
    }

    private static float easeOut(float t) {
        return (float) Math.sin(Math.max(0.0f, Math.min(1.0f, t)) * Math.PI / 2.0);
    }

    private static final class MoteField {
        final long spawnTime;
        double lastTime;
        double emission = RANDOM.nextDouble();
        final List<HealMote> motes = new ArrayList<>();

        MoteField(long spawnTime, double lastTime) {
            this.spawnTime = spawnTime;
            this.lastTime = lastTime;
        }
    }

    private record HealMote(Vec3 origin, Vec3 velocity, double startTime, int maxAge,
                            float halfSize, int variant, double roll, double spin) {}
}
