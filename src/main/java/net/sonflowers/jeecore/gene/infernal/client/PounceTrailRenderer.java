package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.mixin.client.ParticleGravityAccessor;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Emits vanilla volcanic particles and draws the rotating pounce fireball. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class PounceTrailRenderer {
    private static final int FLAME_FRAMES = 8;
    private static final int FRAME_SIZE = 64;
    private static final int TAIL_SEGMENTS = 5;
    private static final double FLAME_FRAMES_PER_TICK = 1.6;
    // The visible flame fills about 11 of the 19 cropped pixels across its height.
    private static final double TAIL_HALF_HEIGHT = 1.25;
    static final RenderType FLAME_TAIL = RenderType.create("infernal_pounce_flame_tail",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                            JeeCore.MOD_ID, "textures/entity/infernal/pounce_fireball.png"), false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final Map<UUID, Trail> TRAILS = new HashMap<>();
    private static ClientLevel level;

    private record Trail(Vec3 position, Vec3 direction, Vec3 wakeDirection, double speed, long seen, long started) {}

    private PounceTrailRenderer() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (level != mc.level) {
            level = mc.level;
            TRAILS.clear();
        }
        if (level == null || mc.player == null || mc.isPaused()) return;
        if (TRAILS.isEmpty() && !InfernalAerialChargeRenderer.isActive()) return;

        long now = level.getGameTime();
        RandomSource random = level.random;
        for (Player player : level.players()) {
            if (!player.isAlive() || player.distanceToSqr(mc.player) > 64 * 64) continue;
            UUID id = player.getUUID();
            Vec3 position = player.position();
            if (InfernalAerialChargeRenderer.isPouncing(id)) {
                Trail previous = TRAILS.get(id);
                Vec3 direction = previous == null ? player.getLookAngle() : previous.direction();
                Vec3 wakeDirection = previous == null ? direction : previous.wakeDirection();
                double speed = previous == null ? player.getDeltaMovement().length() : previous.speed();
                Vec3 center = position.add(0, player.getBbHeight() * 0.52, 0);
                if (previous != null) {
                    Vec3 movement = position.subtract(previous.position());
                    double distance = movement.length();
                    speed = Mth.lerp(0.55, speed, distance <= 8 ? distance : 0);
                    if (distance > 0.04 && distance <= 8) {
                        direction = movement.scale(1 / distance);
                        wakeDirection = wakeDirection.dot(direction) < 0.25 ? direction
                                : wakeDirection.lerp(direction, 0.28).normalize();
                        spawnWake(mc, center.subtract(movement), movement, distance, random);
                    }
                }
                TRAILS.put(id, new Trail(position, direction, wakeDirection, speed, now,
                        previous == null ? now : previous.started()));
                Vec3 spark = center.add(jitter(random, 0.45, 0.38));
                Vec3 velocity = jitter(random, 0.15, 0.06).add(0, 0.09, 0);
                Particle lava = mc.particleEngine.createParticle(ParticleTypes.LAVA,
                        spark.x, spark.y, spark.z, 0, 0, 0);
                if (lava != null) lava.setParticleSpeed(velocity.x, velocity.y, velocity.z);
            }
        }
        TRAILS.values().removeIf(trail -> trail.seen() != now);
    }

    static void spawnWake(Minecraft mc, Vec3 start, Vec3 movement, double distance, RandomSource random) {
        spawnWake(mc, start, movement, distance, random, 1);
    }

    static void spawnWake(Minecraft mc, Vec3 start, Vec3 movement, double distance, RandomSource random, float scale) {
        Vec3 backward = movement.multiply(-1, 0, -1).normalize();
        int samples = Math.min(18, Mth.ceil(distance / 0.27));
        for (int i = 0; i < samples; i++) {
            Vec3 origin = start.add(movement.scale((i + random.nextDouble()) / samples))
                    .add(movement.scale(-0.48 * scale / distance)).add(jitter(random, 0.50 * scale, 0.35 * scale));
            Vec3 drift = backward.scale(0.012 + random.nextDouble() * 0.014);
            Particle smoke = mc.particleEngine.createParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    origin.x, origin.y, origin.z, drift.x, 0, drift.z);
            if (smoke != null) {
                // Vanilla campfire smoke has upward acceleration. Override only these instances.
                ((ParticleGravityAccessor) smoke).jeecore$setGravity(0);
                smoke.setParticleSpeed(drift.x, 0, drift.z);
                if (scale < 1) smoke.scale(scale);
                smoke.setLifetime(Math.round((70 + random.nextInt(26)) * (0.5f + 0.5f * scale)));
            }
        }
    }

    private static Vec3 jitter(RandomSource random, double width, double height) {
        return new Vec3((random.nextDouble() - 0.5) * 2 * width,
                (random.nextDouble() - 0.5) * 2 * height, (random.nextDouble() - 0.5) * 2 * width);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || TRAILS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (level == null || mc.level != level) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = level.getGameTime() + partialTick;
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        // Submit the sprite pass first so the bright core draws over its leading edge.
        VertexConsumer tails = buffers.getBuffer(FLAME_TAIL);
        for (Player player : level.players()) {
            UUID id = player.getUUID();
            Trail trail = TRAILS.get(id);
            if (trail == null || !player.isAlive() || !InfernalAerialChargeRenderer.isPouncing(id)) continue;
            if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == player) continue;
            Vec3 center = player.getPosition(partialTick).add(0, player.getBbHeight() * 0.52, 0).subtract(camera);
            drawFlameTail(tails, matrix, center.subtract(trail.direction().scale(0.15)),
                    trail.direction(), trail.wakeDirection(), trail.speed(), 1, time - trail.started(), player.getId());
        }
        buffers.endBatch(FLAME_TAIL);

        VertexConsumer fireballs = buffers.getBuffer(PounceFireball.LAYER);
        for (Player player : level.players()) {
            Trail trail = TRAILS.get(player.getUUID());
            if (trail == null || !player.isAlive() || !InfernalAerialChargeRenderer.isPouncing(player.getUUID())) continue;
            if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == player) continue;
            Vec3 center = player.getPosition(partialTick).add(0, player.getBbHeight() * 0.52, 0).subtract(camera);
            PounceFireball.draw(fireballs, matrix, center, (float) (time - trail.started()), player.getId());
        }
        buffers.endBatch(PounceFireball.LAYER);
    }

    static void drawFlameTail(VertexConsumer vertices, Matrix4f matrix, Vec3 front, Vec3 direction,
                              Vec3 wakeDirection, double speed, double scale, double age, int entityId) {
        Vec3 reference = Math.abs(direction.y) < 0.98 ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
        Vec3 side = direction.cross(reference).normalize();
        Vec3 up = side.cross(direction).normalize();
        double length = (2.8 + Mth.clamp(speed, 0, 1.8) * 1.25) * scale;
        Vec3 verticalSpan = up.scale(TAIL_HALF_HEIGHT * scale);
        Vec3 horizontalSpan = side.scale(TAIL_HALF_HEIGHT * scale);
        Vec3 lag = wakeDirection.subtract(direction.scale(wakeDirection.dot(direction)));
        Vec3 bend = lag.scale(-length * 0.35);
        int frame = Math.floorMod(Mth.floor(age * FLAME_FRAMES_PER_TICK) + (entityId & 7), FLAME_FRAMES);
        // Crop only the transparent padding around the shared bounds of all eight frames.
        float u0 = 12f / FRAME_SIZE;
        float u1 = 58f / FRAME_SIZE;
        float v0 = (frame * FRAME_SIZE + 27f) / (FRAME_SIZE * FLAME_FRAMES);
        float v1 = (frame * FRAME_SIZE + 46f) / (FRAME_SIZE * FLAME_FRAMES);
        if ((entityId & 1) != 0) {
            float top = v0;
            v0 = v1;
            v1 = top;
        }
        // Both ribbons share one curved centerline and sample consecutive slices of the same frame.
        Vec3 near = front;
        for (int i = 0; i < TAIL_SEGMENTS; i++) {
            float start = (float) i / TAIL_SEGMENTS;
            float end = (float) (i + 1) / TAIL_SEGMENTS;
            Vec3 far = front.subtract(direction.scale(length * end)).add(bend.scale(end * end));
            float nearU = Mth.lerp(start, u1, u0);
            float farU = Mth.lerp(end, u1, u0);
            drawTailSegment(vertices, matrix, near, far, verticalSpan, nearU, farU, v0, v1);
            drawTailSegment(vertices, matrix, near, far, horizontalSpan, nearU, farU, v1, v0);
            near = far;
        }
    }

    private static void drawTailSegment(VertexConsumer vertices, Matrix4f matrix, Vec3 near, Vec3 far, Vec3 height,
                                        float nearU, float farU, float v0, float v1) {
        tailVertex(vertices, matrix, far.add(height), farU, v0);
        tailVertex(vertices, matrix, far.subtract(height), farU, v1);
        tailVertex(vertices, matrix, near.subtract(height), nearU, v1);
        tailVertex(vertices, matrix, near.add(height), nearU, v0);
    }

    private static void tailVertex(VertexConsumer vertices, Matrix4f matrix, Vec3 point, float u, float v) {
        vertices.addVertex(matrix, (float) point.x, (float) point.y, (float) point.z)
                .setUv(u, v).setColor(255, 255, 255, 255);
    }
}
