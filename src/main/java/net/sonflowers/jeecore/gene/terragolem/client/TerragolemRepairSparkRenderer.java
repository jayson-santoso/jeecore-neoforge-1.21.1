package net.sonflowers.jeecore.gene.terragolem.client;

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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Animated, camera-facing sparks and vent smoke for refueling, repair, and beam effects. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerragolemRepairSparkRenderer {
    private static final int SMALL_SPARKS = 5;
    private static final int MAX_SPARKS = 384;
    private static final int HALO_SIDES = 12;
    private static final double GOLDEN_ANGLE = 2.39996323;
    private static final int IGNITION_BURST_FRAMES = 7;
    private static final int IGNITION_BURST_SHEET_ROWS = 8;
    private static final float IGNITION_BURST_LIFETIME = IGNITION_BURST_FRAMES * 20.0f / 12.0f;
    private static final double IGNITION_BURST_INTERVAL = 0.9;
    private static final RenderType HALO_LAYER = RenderType.create("terragolem_spark_glow",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLES, 4096, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final Sprite SMALL = new Sprite("explosion", 7, 8, false);
    private static final Sprite IGNITION_BURST = new Sprite("infernal_ignition_spark",
            "textures/entity/infernal/ignition_spark_burst.png",
            IGNITION_BURST_FRAMES, IGNITION_BURST_SHEET_ROWS, 32, false);
    private static final Sprite[] BURSTS = {
            new Sprite("round_burst", 5, 5, false),
            new Sprite("split_burst", 5, 5, false),
            new Sprite("radial_burst", 5, 5, false)
    };
    private static final Sprite[] SMOKE = {
            new Sprite("vent_smoke_wedge", 6, 6, true),
            new Sprite("vent_smoke_fold", 6, 6, true),
            new Sprite("vent_smoke_ragged", 6, 6, true)
    };
    private static final ArrayDeque<Spark> SPARKS = new ArrayDeque<>();
    private static ClientLevel level;

    private record Spark(Sprite sprite, Vec3 origin, Vec3 drift, double startedAt, float lifetime,
                         float size, boolean flip, float roll) {
        Vec3 center(Vec3 camera, float progress) {
            float remaining = 1 - progress;
            float travel = 1 - remaining * remaining;
            if (sprite.smoke()) travel *= 2 - travel;
            return origin.add(drift.scale(travel)).subtract(camera);
        }
    }

    private record Sprite(RenderType layer, int frames, int rows, float uvInset, boolean smoke) {
        Sprite(String name, int frames, int rows, boolean smoke) {
            this("terragolem_refuel_" + name, "textures/entity/terragolem/sparks/" + name + ".png",
                    frames, rows, 32, smoke);
        }

        Sprite(String layerName, String texture, int frames, int rows, int frameSize, boolean smoke) {
            this(RenderType.create(layerName, DefaultVertexFormat.POSITION_TEX_COLOR,
                    VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                            .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                                    JeeCore.MOD_ID, texture), false, false))
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setCullState(RenderStateShard.NO_CULL)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .createCompositeState(false)), frames, rows, 0.5f / frameSize, smoke);
        }
    }

    private TerragolemRepairSparkRenderer() {}

    public static void spawnIgnitionBurst(Vec3 origin, boolean timedHit) {
        Minecraft minecraft = Minecraft.getInstance();
        if (syncLevel(minecraft) == null) return;
        RandomSource random = level.random;
        double now = level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        addIgnitionSpark(random, origin, Vec3.ZERO, now, timedHit ? 2.75f : 2.45f);
        if (!timedHit) return;

        double angle = random.nextDouble() * Mth.TWO_PI;
        for (int wave = 1; wave <= 3; wave++) {
            Vec3 direction = radial(angle + wave * GOLDEN_ANGLE);
            Vec3 start = origin.add(direction.scale(0.24 + 0.11 * wave))
                    .add(0, (random.nextDouble() - 0.35) * 0.7, 0);
            Vec3 drift = direction.scale(0.48 + 0.11 * wave).add(0, 0.15 + 0.12 * wave, 0);
            addIgnitionSpark(random, start, drift, now + wave * IGNITION_BURST_INTERVAL, 2.6f - 0.23f * wave);
        }
    }

    private static void addIgnitionSpark(RandomSource random, Vec3 origin, Vec3 drift, double startedAt, float size) {
        add(new Spark(IGNITION_BURST, origin, drift, startedAt, IGNITION_BURST_LIFETIME, size,
                random.nextBoolean(), (random.nextFloat() - 0.5f) * 2.3f));
    }

    public static void spawn(UUID playerId, boolean includeSparks) {
        Minecraft minecraft = Minecraft.getInstance();
        if (syncLevel(minecraft) == null) return;
        Player player = level.getPlayerByUUID(playerId);
        if (player == null) return;

        RandomSource random = level.random;
        double now = level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        float scale = Math.max(0.7f, player.getBbHeight() / 1.8f);
        float radius = player.getBbWidth() * 0.5f;
        if (includeSparks) spawnSparks(player, random, now, scale, radius);
        ventSmoke(player, random, now, scale, radius);
    }

    private static void spawnSparks(Player player, RandomSource random, double now, float scale, float radius) {
        double startAngle = random.nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < SMALL_SPARKS; i++) {
            Vec3 direction = radial(startAngle + i * GOLDEN_ANGLE);
            Vec3 origin = player.position().add(direction.scale(radius + (0.10 + random.nextDouble() * 0.18) * scale))
                    .add(0, player.getBbHeight() * (0.16 + 0.76 * (i + random.nextDouble()) / SMALL_SPARKS), 0);
            Vec3 drift = direction.scale((0.13 + random.nextDouble() * 0.20) * scale)
                    .add(0, (random.nextDouble() - 0.4) * 0.17 * scale, 0);
            add(new Spark(SMALL, origin, drift, now + random.nextDouble() * 2.0,
                    7.0f + random.nextFloat() * 3.0f, (0.18f + random.nextFloat() * 0.10f) * scale,
                    random.nextBoolean(), 0.0f));
        }

        Sprite burst = BURSTS[random.nextInt(BURSTS.length)];
        Vec3 direction = radial(startAngle);
        Vec3 origin = player.position().add(direction.scale(radius + 0.26 * scale))
                .add(0, player.getBbHeight() * 0.46, 0);
        add(new Spark(burst, origin, direction.scale(0.22 * scale).add(0, 0.08 * scale, 0),
                now, 10.0f + random.nextFloat() * 2.0f, 0.56f * scale, random.nextBoolean(), 0.0f));
    }

    private static void ventSmoke(Player player, RandomSource random, double now, float scale, float radius) {
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 across = new Vec3(-forward.z, 0, forward.x);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 outward = across.scale(side);
            for (int puff = 0; puff < 2; puff++) {
                Vec3 origin = ventOrigin(player, random, forward, outward, radius, scale);
                double distance = (1.04 + random.nextDouble() * 0.16) * scale;
                Vec3 drift = outward.yRot((random.nextFloat() - 0.5f) * 0.70f).scale(distance)
                        .add(0, distance * (0.28 + random.nextDouble() * 0.38), 0);
                addSmoke(random, origin, drift, now + puff * 2.4,
                        (0.96f + random.nextFloat() * 0.20f) * scale, side < 0);
            }
        }
    }

    static void spawnHeatSmoke(Player player, double now, float intensity) {
        if (syncLevel(Minecraft.getInstance()) == null || player.level() != level) return;
        RandomSource random = level.random;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        boolean left = random.nextBoolean();
        Vec3 outward = new Vec3(-forward.z, 0, forward.x).scale(left ? -1 : 1);
        float scale = Math.max(0.7f, player.getBbHeight() / 1.8f);
        Vec3 origin = ventOrigin(player, random, forward, outward, player.getBbWidth() * 0.5f, scale);
        Vec3 drift = outward.yRot((random.nextFloat() - 0.5f) * 0.80f)
                .scale((0.35 + 0.20 * intensity + random.nextDouble() * 0.20) * scale)
                .add(0, (0.52 + random.nextDouble() * 0.51) * scale, 0);
        addSmoke(random, origin, drift, now, (0.68f + 0.30f * intensity) * scale, left);
    }

    public static void spawnArmorGraceSmoke(UUID playerId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (syncLevel(minecraft) == null) return;
        Player player = level.getPlayerByUUID(playerId);
        if (player == null) return;
        double now = level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        spawnHeatSmoke(player, now, 0.75f);
    }

    public static void spawnBeamSmoke(UUID playerId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (syncLevel(minecraft) == null) return;
        Player player = level.getPlayerByUUID(playerId);
        if (player == null) return;

        RandomSource random = level.random;
        double now = level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        float scale = Math.max(0.7f, player.getBbHeight() / 1.8f);
        Vec3 backward = Vec3.directionFromRotation(0, player.getYRot()).scale(-1);
        Vec3 rear = player.getEyePosition().add(backward.scale(0.28 * scale));
        for (int i = 0; i < 4; i++) {
            float angle = (i - 1.5f) * 0.35f + (random.nextFloat() - 0.5f) * 0.20f;
            Vec3 direction = backward.yRot(angle);
            Vec3 origin = rear.add(direction.scale(0.14 * scale))
                    .add(0, (random.nextDouble() - 0.5) * 0.18 * scale, 0);
            Vec3 drift = direction.scale((0.40 + random.nextDouble() * 0.38) * scale)
                    .add(0, (0.28 + random.nextDouble() * 0.38) * scale, 0);
            addSmoke(random, origin, drift, now + i * 1.35, (0.57f + random.nextFloat() * 0.18f) * scale,
                    random.nextBoolean());
        }
    }

    private static Vec3 ventOrigin(Player player, RandomSource random, Vec3 forward, Vec3 outward,
                                   float radius, float scale) {
        return player.position().add(outward.scale(radius * (0.8 + random.nextDouble() * 0.26)))
                .add(forward.scale((random.nextDouble() - 0.5) * 0.34 * scale))
                .add(0, player.getBbHeight() * (0.46 + random.nextDouble() * 0.33), 0);
    }

    private static void addSmoke(RandomSource random, Vec3 origin, Vec3 drift, double now, float size, boolean flip) {
        Sprite sprite = SMOKE[random.nextInt(SMOKE.length)];
        float roll = (random.nextFloat() - 0.5f) * 0.65f;
        add(new Spark(sprite, origin, drift, now, 26.0f + random.nextFloat() * 6.0f, size, flip, roll));
    }

    private static Vec3 radial(double angle) {
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    private static void add(Spark spark) {
        if (SPARKS.size() == MAX_SPARKS) SPARKS.removeFirst();
        SPARKS.addLast(spark);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (syncLevel(minecraft) == null || SPARKS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(true);
        SPARKS.removeIf(spark -> now - spark.startedAt() >= spark.lifetime());
        if (SPARKS.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        Vec3 right = new Vec3(new Vector3f(1, 0, 0).rotate(event.getCamera().rotation()));
        Vec3 up = new Vec3(new Vector3f(0, 1, 0).rotate(event.getCamera().rotation()));
        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = minecraft.renderBuffers().bufferSource();
        boolean firstPerson = minecraft.options.getCameraType().isFirstPerson();
        VertexConsumer halos = buffers.getBuffer(HALO_LAYER);
        for (Spark spark : SPARKS) {
            if (spark.sprite().smoke()) continue;
            float progress = (float) ((now - spark.startedAt()) / spark.lifetime());
            if (progress < 0 || progress >= 0.78f) continue;
            Vec3 center = spark.center(camera, progress);
            if (firstPerson && center.lengthSqr() < 0.30) continue;
            float heat = Mth.clamp(0.16f + progress / 0.32f, 0, 1)
                    * (1 - Mth.clamp((progress - 0.46f) / 0.32f, 0, 1));
            drawHalo(halos, matrix, center, right, up, spark.size() * (0.20f + 0.52f * heat), heat);
        }
        buffers.endBatch(HALO_LAYER);

        for (Spark spark : SPARKS) {
            float progress = (float) ((now - spark.startedAt()) / spark.lifetime());
            if (progress < 0) continue;
            Vec3 center = spark.center(camera, progress);
            if (firstPerson && center.lengthSqr() < 0.30) continue;
            draw(buffers.getBuffer(spark.sprite().layer()), matrix, spark, center, right, up, progress);
        }
        buffers.endBatch(SMALL.layer());
        buffers.endBatch(IGNITION_BURST.layer());
        for (Sprite burst : BURSTS) buffers.endBatch(burst.layer());
        for (Sprite smoke : SMOKE) buffers.endBatch(smoke.layer());
    }

    private static void drawHalo(VertexConsumer vertices, Matrix4f matrix, Vec3 center, Vec3 right,
                                 Vec3 up, float radius, float heat) {
        int hotAlpha = Math.round(135 * heat);
        int warmAlpha = Math.round(39 * heat);
        Vec3 previous = right.scale(radius);
        for (int side = 1; side <= HALO_SIDES; side++) {
            float angle = side * Mth.TWO_PI / HALO_SIDES;
            Vec3 outer = right.scale(radius * Mth.cos(angle)).add(up.scale(radius * Mth.sin(angle)));
            Vec3 innerA = center.add(previous.scale(0.36));
            Vec3 innerB = center.add(outer.scale(0.36));
            Vec3 outerA = center.add(previous);
            Vec3 outerB = center.add(outer);
            haloVertex(vertices, matrix, center, 166, hotAlpha);
            haloVertex(vertices, matrix, innerA, 94, warmAlpha);
            haloVertex(vertices, matrix, innerB, 94, warmAlpha);
            haloVertex(vertices, matrix, innerA, 94, warmAlpha);
            haloVertex(vertices, matrix, outerA, 55, 0);
            haloVertex(vertices, matrix, outerB, 55, 0);
            haloVertex(vertices, matrix, innerA, 94, warmAlpha);
            haloVertex(vertices, matrix, outerB, 55, 0);
            haloVertex(vertices, matrix, innerB, 94, warmAlpha);
            previous = outer;
        }
    }

    private static void haloVertex(VertexConsumer vertices, Matrix4f matrix, Vec3 position, int green, int alpha) {
        vertices.addVertex(matrix, (float) position.x, (float) position.y, (float) position.z)
                .setColor(255, green, 29, alpha);
    }

    private static ClientLevel syncLevel(Minecraft minecraft) {
        if (minecraft.level != level) {
            SPARKS.clear();
            level = minecraft.level;
        }
        return level;
    }

    private static void draw(VertexConsumer vertices, Matrix4f matrix, Spark spark, Vec3 center,
                             Vec3 right, Vec3 up, float progress) {
        Sprite sprite = spark.sprite();
        int frame = Math.min(sprite.frames() - 1, (int) (progress * sprite.frames()));
        float inset = sprite.uvInset();
        float top = (frame + inset) / sprite.rows();
        float bottom = (frame + 1 - inset) / sprite.rows();
        float left = spark.flip() ? 1 - inset : inset;
        float rightUv = 1 - left;
        float fadeStart = sprite.smoke() ? 0.60f : 0.80f;
        float fade = 1 - Mth.clamp((progress - fadeStart) / (1 - fadeStart), 0, 1);
        int alpha = Math.round((sprite.smoke() ? 228 : 255) * fade);
        float halfSize = spark.size() * (sprite.smoke() ? 0.44f + 0.16f * progress : 0.5f);
        float roll = spark.roll() * (1.0f + 0.4f * progress);
        float cosine = Mth.cos(roll);
        float sine = Mth.sin(roll);
        Vec3 x = right.scale(cosine).add(up.scale(sine)).scale(halfSize);
        Vec3 y = up.scale(cosine).subtract(right.scale(sine)).scale(halfSize);
        vertex(vertices, matrix, center.subtract(x).add(y), left, top, alpha);
        vertex(vertices, matrix, center.subtract(x).subtract(y), left, bottom, alpha);
        vertex(vertices, matrix, center.add(x).subtract(y), rightUv, bottom, alpha);
        vertex(vertices, matrix, center.add(x).add(y), rightUv, top, alpha);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, Vec3 position,
                               float u, float v, int alpha) {
        vertices.addVertex(matrix, (float) position.x, (float) position.y, (float) position.z)
                .setUv(u, v).setColor(255, 255, 255, alpha);
    }
}
