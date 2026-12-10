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
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class IgnitionEmberTrail {
    private static final int MAX_EMBERS = 512;
    private static final int HOT = 0xFFFFBD41;
    private static final int RED = 0xFFA12412;
    private static final int CHAR = 0xFF210D0B;
    private static final RenderType EMBER_LAYER = RenderType.create("infernal_ignition_embers",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));
    private static final ArrayDeque<Ember> EMBERS = new ArrayDeque<>();
    private static ClientLevel level;

    private record Ember(Vec3 origin, Vec3 motion, long born, int lifetime, float size, float angle, float spin) {}

    private IgnitionEmberTrail() {}

    public static void spawnFlickSparks(int playerId) {
        syncLevel(Minecraft.getInstance().level);
        if (level == null || !(level.getEntity(playerId) instanceof Player player) || player.isInvisible()) return;
        Vec3 forward = Vec3.directionFromRotation(0, player.yBodyRot);
        double side = player.getMainArm() == HumanoidArm.LEFT ? 1 : -1;
        Vec3 outward = new Vec3(-forward.z, 0, forward.x).scale(side);
        float scale = player.getScale();
        Vec3 offhand = player.position().add(outward.scale(0.40 * scale)).add(forward.scale(0.25 * scale))
                .add(0, player.getBbHeight() * 0.62, 0);
        RandomSource random = level.getRandom();
        long now = level.getGameTime();
        for (int i = 0; i < 6; i++) {
            Vec3 motion = outward.scale(0.014 + random.nextDouble() * 0.045)
                    .add(forward.scale(0.015 + random.nextDouble() * 0.050))
                    .add(0, 0.026 + random.nextDouble() * 0.065, 0);
            addEmber(offhand, motion, now, random, 0.65f + random.nextFloat() * 0.26f);
        }
    }

    public static void spawnRageBurst(UUID playerId) {
        syncLevel(Minecraft.getInstance().level);
        if (level == null) return;
        Player player = level.getPlayerByUUID(playerId);
        if (player == null) return;
        RandomSource random = level.random;
        long now = level.getGameTime();
        Vec3 torso = player.position().add(0, player.getBbHeight() * 0.62, 0);
        double phase = random.nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < 26; i++) {
            double angle = phase + i * 2.39996323;
            Vec3 outward = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            Vec3 origin = torso.add(outward.scale(0.18 + random.nextDouble() * 0.18))
                    .add(0, (random.nextDouble() - 0.5) * 0.46, 0);
            Vec3 motion = outward.scale(0.075 + random.nextDouble() * 0.11)
                    .add(0, (random.nextDouble() - 0.20) * 0.13, 0);
            addEmber(origin, motion, now, random, 0.85f + random.nextFloat() * 0.3f);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        syncLevel(minecraft.level);
        if (level == null || minecraft.player == null || minecraft.isPaused()) return;
        long now = level.getGameTime();
        EMBERS.removeIf(ember -> now - ember.born() >= ember.lifetime());

        for (Player player : level.players()) {
            if (!player.isAlive() || player.isInvisible() || player.isSpectator()
                    || player.distanceToSqr(minecraft.player) > 48 * 48) continue;
            boolean raging = RageManager.isRaging(player.getUUID());
            if (!raging && !InfernalChargeVfxRenderer.isIgnitionArmed(player)) continue;
            Vec3 movement = player.position().subtract(player.getPosition(0));
            double speed = movement.length();
            boolean moving = speed > 0.025 && speed < 2.0;
            Vec3 drift = moving ? movement.scale(Math.min(1, 0.35 / speed)) : Vec3.ZERO;
            long phase = now + player.getId();
            if (raging) {
                int armInterval = moving ? 2 : 4;
                if (phase % armInterval == 0) {
                    boolean right = (phase / armInterval & 1) != 0;
                    spawnArm(player, drift, now, level.random, right, 0.85f);
                } else if (phase % 3 == 0
                        && !(minecraft.options.getCameraType().isFirstPerson() && minecraft.getCameraEntity() == player)) {
                    spawnEye(player, drift, now, level.random);
                }
            } else if (moving || phase % 4 == 0) {
                spawnArm(player, drift, now, level.random, player.getMainArm() == HumanoidArm.LEFT, 1.0f);
            }
        }
    }

    private static void spawnArm(Player player, Vec3 movement, long now, RandomSource random, boolean right, float scale) {
        Vec3 forward = Vec3.directionFromRotation(0, player.yBodyRot);
        Vec3 outward = new Vec3(-forward.z, 0, forward.x).scale(right ? 1 : -1);
        // Match the side and phase of the walking arm so embers shed near the forearm flame.
        float walkPhase = player.walkAnimation.position() * 0.6662f + (right ? Mth.PI : 0);
        float swing = Mth.cos(walkPhase) * player.walkAnimation.speed();
        double shoulder = player.getBbHeight() * 0.81;
        double reach = player.getBbHeight() * (0.10 + random.nextDouble() * 0.09);
        Vec3 origin = player.position()
                .add(outward.scale(player.getBbWidth() * (0.60 + random.nextDouble() * 0.18)))
                .add(forward.scale(-Mth.sin(swing) * reach + (random.nextDouble() - 0.5) * 0.09))
                .add(0, shoulder - Mth.cos(swing) * reach, 0);
        Vec3 motion = outward.scale(0.013 + random.nextDouble() * 0.014)
                .add(forward.scale((random.nextDouble() - 0.5) * 0.034))
                .add(0, 0.039 + random.nextDouble() * 0.031, 0)
                .subtract(movement.scale(0.13));
        addEmber(origin, motion, now, random, scale);
    }

    private static void spawnEye(Player player, Vec3 movement, long now, RandomSource random) {
        float yaw = player.getYHeadRot();
        Vec3 forward = Vec3.directionFromRotation(player.getXRot(), yaw);
        Vec3 right = Vec3.directionFromRotation(0, yaw + 90);
        double side = random.nextBoolean() ? -1 : 1;
        Vec3 origin = player.getEyePosition()
                .add(forward.scale(0.30 * player.getScale()))
                .add(right.scale(side * 0.18 * player.getScale()))
                .add(0, 0.025 * player.getScale(), 0);
        Vec3 motion = forward.scale(0.012)
                .add(right.scale(side * 0.024))
                .add(0, 0.037 + random.nextDouble() * 0.025, 0)
                .subtract(movement.scale(0.16));
        addEmber(origin, motion, now, random, 0.65f);
    }

    private static void addEmber(Vec3 origin, Vec3 motion, long now, RandomSource random, float scale) {
        if (EMBERS.size() == MAX_EMBERS) EMBERS.removeFirst();
        EMBERS.addLast(new Ember(origin, motion, now, 13 + random.nextInt(8),
                scale * (0.017f + random.nextFloat() * 0.016f),
                random.nextFloat() * Mth.HALF_PI, (random.nextFloat() - 0.5f) * 0.19f));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        syncLevel(minecraft.level);
        if (level == null || EMBERS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        Vec3 right = new Vec3(event.getCamera().getLeftVector()).scale(-1);
        Vec3 up = new Vec3(event.getCamera().getUpVector());
        Matrix4f pose = event.getPoseStack().last().pose();
        var buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer vertices = buffers.getBuffer(EMBER_LAYER);
        for (Ember ember : EMBERS) {
            float age = (float) Math.max(0, now - ember.born());
            float life = age / ember.lifetime();
            if (life >= 1) continue;
            // Slow the initial drift as the ember cools into ash.
            Vec3 center = ember.origin().add(ember.motion().scale(age * (1 - life * 0.44f))).subtract(camera);
            if (center.lengthSqr() < 0.09) continue;
            int color = life < 0.45f ? FastColor.ARGB32.lerp(life / 0.45f, HOT, RED)
                    : FastColor.ARGB32.lerp(Mth.clamp((life - 0.45f) / 0.34f, 0, 1), RED, CHAR);
            int alpha = Math.round(235 * (1 - Mth.clamp((life - 0.54f) / 0.46f, 0, 1)));
            drawPixel(vertices, pose, center, right, up, ember.size() * (1 - life * 0.45f),
                    ember.angle() + age * ember.spin(), FastColor.ARGB32.color(alpha, color));
        }
        buffers.endBatch(EMBER_LAYER);
    }

    private static void drawPixel(VertexConsumer vertices, Matrix4f pose, Vec3 center, Vec3 right, Vec3 up,
                                  float size, float angle, int color) {
        float cosine = Mth.cos(angle);
        float sine = Mth.sin(angle);
        Vec3 x = right.scale(cosine).add(up.scale(sine)).scale(size);
        Vec3 y = up.scale(cosine).subtract(right.scale(sine)).scale(size);
        vertex(vertices, pose, center.subtract(x).add(y), color);
        vertex(vertices, pose, center.subtract(x).subtract(y), color);
        vertex(vertices, pose, center.add(x).subtract(y), color);
        vertex(vertices, pose, center.add(x).add(y), color);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f pose, Vec3 point, int color) {
        vertices.addVertex(pose, (float) point.x, (float) point.y, (float) point.z).setColor(color);
    }

    private static void syncLevel(ClientLevel current) {
        if (current != level) {
            EMBERS.clear();
            level = current;
        }
    }
}
