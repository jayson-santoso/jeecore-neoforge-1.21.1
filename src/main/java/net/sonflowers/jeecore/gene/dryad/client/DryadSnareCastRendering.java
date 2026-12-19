package net.sonflowers.jeecore.gene.dryad.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.sonflowers.jeecore.JeeCore;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

/** First-person arms and magic overlays for the Dryad's secondary cast. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class DryadSnareCastRendering {
    private static final float DURATION = 20;
    private static final float POSE_LENGTH = 30;
    private static final Vec3 REST = new Vec3(0.64, -1.12, -0.47);
    private static final Vec3 WINDUP = new Vec3(0.40, -0.32, -0.53);
    private static final Vec3 PUSH = new Vec3(0.34, -0.20, -1.14);
    private static final float WINDUP_END = 5;
    private static final float PUSH_START = 10;
    private static final float IMPACT = 15;
    private static final float BLOB_FADE = 7.5f;
    private static final int HALO_OVERLAY = 0xE2FFB9;
    private static final float SKIN_PIXEL = 1 / 16.0f;
    // Same third frame as the fruit landing marker. Keep nearest-neighbor sampling.
    private static final float V0 = 2 / 6.0f;
    private static final float V1 = 3 / 6.0f;
    private static final RenderType HALO = RenderType.create("dryad_snare_halo",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1024, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.fromNamespaceAndPath(
                            JeeCore.MOD_ID, "textures/entity/terragolem/shockwave/ring.png"), false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    private static final int[] GREENS = {0, 0x374F1C, 0x609D2E, 0xB2EB5B, 0xDFFFA4, 0xE4FFEE};
    private static final RenderType[] CLOUDS = cloudLayers();
    private static RenderType[] cloudLayers() {
        RenderType[] layers = new RenderType[8];
        for (int frame = 0; frame < layers.length; frame++) {
            layers[frame] = RenderType.create("dryad_snare_cloud_" + frame,
                    DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(DryadHealSpriteShader::get))
                            .setTextureState(new RenderStateShard.TextureStateShard(ResourceLocation.withDefaultNamespace(
                                    "textures/particle/generic_" + (7 - frame) + ".png"), false, false))
                            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                            .setCullState(RenderStateShard.NO_CULL).createCompositeState(false));
        }
        return layers;
    }
    private record Blob(float start, float arrival, float lane, float drift, float size, float opacity, int tint) {}
    private static Blob[] leftBlobs = {};
    private static Blob[] rightBlobs = {};

    // Pick paths once per cast so the blobs never jitter between frames.
    private static Blob[] newBlobs() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Blob[] blobs = new Blob[random.nextInt(2, 4)];
        int direction = random.nextBoolean() ? 1 : -1;
        for (int i = 0; i < blobs.length; i++) {
            float lane = direction * (2f * i / (blobs.length - 1) - 1);
            float warmth = random.nextFloat(-.04f, .04f);
            int tint = ((int)((140 / 255f + warmth) * 255) << 16) | (209 << 8)
                    | (int)((87 / 255f - warmth * .5f) * 255);
            blobs[i] = new Blob(2.5f + i * .7f + random.nextFloat(),
                    IMPACT - 1.6f + i * .7f + random.nextFloat(),
                    lane + random.nextFloat(-0.15f, 0.15f), random.nextFloat(-0.6f, 0.6f), random.nextFloat(1.6f, 2.8f), random.nextFloat(.24f, .50f), tint);
        }
        return blobs;
    }

    private static int startedAt;
    private static Level castLevel;
    private static int casterId;

    private DryadSnareCastRendering() {}

    public static void start() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        castLevel = player.level();
        casterId = player.getId();
        leftBlobs = newBlobs();
        rightBlobs = newBlobs();
        startedAt = player.tickCount;
    }

    public static boolean isCasting(LocalPlayer player, float partial) {
        var mc = Minecraft.getInstance();
        float age = age(player, partial);
        return castLevel == player.level() && casterId == player.getId()
                && age >= 0 && age < DURATION && !player.isScoping()
                && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == player;
    }

    @SubscribeEvent
    public static void hideHeldItems(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && isCasting(player, event.getPartialTick())) event.setCanceled(true);
    }

    public static void render(LocalPlayer player, float partial, PoseStack pose,
                              MultiBufferSource buffers, int light) {
        float age = age(player, partial) * POSE_LENGTH / DURATION;
        Vec3 palm = palmAt(age);
        for (HumanoidArm hand : HumanoidArm.values()) {
            int side = hand == HumanoidArm.LEFT ? -1 : 1;
            Vec3 handPos = palm.multiply(side, 1, 1);
            DryadThrowRendering.renderFirstPersonSkinArm(player, hand, pose, buffers, light,
                    handPos, armDirection(side, handPos));
        }

        if (age > WINDUP_END && age < IMPACT + 10) {
            drawHalos(buffers.getBuffer(HALO), pose, palm, age);
        }
        if (age > 2 && age < IMPACT + 2.5f + BLOB_FADE) {
            boolean slim = player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
            drawPuffs(buffers, pose, palm, -1, age, slim, leftBlobs);
            drawPuffs(buffers, pose, palm, 1, age, slim, rightBlobs);
        }
    }

    private static void drawHalos(VertexConsumer buffer, PoseStack pose, Vec3 palm, float age) {
        float travel = Math.max(0, age - IMPACT) / 10;
        float spread = 1 - (1 - travel) * (1 - travel);
        float radius = 5.4f - 1.7f * ease(WINDUP_END, IMPACT, age) + 4.2f * spread;
        float opacity = ease(WINDUP_END, 10, age) * (1 - ease(0.18f, 1, travel));
        for (int side = -1; side <= 1; side += 2) {
            Vec3 origin = age < IMPACT ? palm : PUSH;
            pose.pushPose();
            pose.translate(side * (origin.x + 0.12 * travel), origin.y + 0.05, origin.z - 0.48 * travel);
            pose.scale(SKIN_PIXEL, SKIN_PIXEL, SKIN_PIXEL);
            Matrix4f matrix = pose.last().pose();
            ring(buffer, matrix, radius, ((int) (225 * opacity) << 24) | GREENS[3]);
            ring(buffer, matrix, radius * 1.15f, ((int) (96 * opacity) << 24) | HALO_OVERLAY);
            pose.popPose();
        }
    }

    private static void drawPuffs(MultiBufferSource buffers, PoseStack pose, Vec3 palm, int side,
                                  float age, boolean slim, Blob[] blobs) {
        Vec3 hand = palm.multiply(side, 1, 1);
        Vec3 direction = armDirection(side, hand);
        // Sample the actual arm transform, then face the sprites toward the camera.
        PoseStack arm = new PoseStack();
        DryadThrowRendering.positionFirstPersonArm(arm, side, hand, direction);
        arm.scale(SKIN_PIXEL, SKIN_PIXEL, SKIN_PIXEL);
        float center = -side * (slim ? 0.5f : 1);
        Vec3 across = new Vec3(direction.y, -direction.x, 0).normalize();
        Vector3f point = new Vector3f();
        for (Blob blob : blobs) {
            float t = (age - blob.start) / (blob.arrival - blob.start);
            float fade = ease(blob.arrival, blob.arrival + BLOB_FADE, age);
            if (t <= 0 || fade >= 1) continue;
            float progress = Math.min(1, t);
            float row = Mth.lerp(progress, -1, 10) + fade;
            arm.last().pose().transformPosition(center, row, 0, point);
            double lateral = blob.lane * (slim ? 1.6 : 1.9) + blob.drift * Math.sin(progress * Math.PI);
            float opacity = ease(0, 0.18f, t) * (1 - fade);
            int frame = Math.clamp(Mth.floor(progress * 7), 0, 7);
            pose.pushPose();
            pose.translate(point.x + across.x * lateral * SKIN_PIXEL,
                    point.y + across.y * lateral * SKIN_PIXEL, point.z + 2.6f * SKIN_PIXEL);
            pose.scale(SKIN_PIXEL, SKIN_PIXEL, SKIN_PIXEL);
            float size = blob.size * (1 + .35f * progress);
            int color = ((int)(255 * opacity * blob.opacity) << 24) | blob.tint;
            cloudQuad(buffers.getBuffer(CLOUDS[frame]), pose.last().pose(), size, color);
            pose.popPose();
        }
    }

    private static void cloudQuad(VertexConsumer buffer, Matrix4f matrix, float size, int color) {
        buffer.addVertex(matrix, -size, -size, 0).setUv(0, 1).setColor(color);
        buffer.addVertex(matrix, size, -size, 0).setUv(1, 1).setColor(color);
        buffer.addVertex(matrix, size, size, 0).setUv(1, 0).setColor(color);
        buffer.addVertex(matrix, -size, size, 0).setUv(0, 0).setColor(color);
    }

    private static void ring(VertexConsumer buffer, Matrix4f matrix, float r, int color) {
        buffer.addVertex(matrix, -r, -r, 0).setUv(0, V1).setColor(color);
        buffer.addVertex(matrix,  r, -r, 0).setUv(1, V1).setColor(color);
        buffer.addVertex(matrix,  r,  r, 0).setUv(1, V0).setColor(color);
        buffer.addVertex(matrix, -r,  r, 0).setUv(0, V0).setColor(color);
    }

    private static Vec3 armDirection(int side, Vec3 palm) {
        return palm.subtract(new Vec3(side * 0.72, -0.86, -0.20)).normalize();
    }

    private static float age(LocalPlayer player, float partial) {
        return player.tickCount - startedAt + partial;
    }

    private static Vec3 palmAt(float age) {
        // Gather inward, dip the wrists, then open out through the thrust.
        float lift = ease(0, WINDUP_END, age);
        float thrust = ease(PUSH_START, IMPACT, age);
        float dip = ease(WINDUP_END, PUSH_START, age);
        Vec3 primed = REST.lerp(WINDUP, lift).add(-0.09 * lift * (1 - lift) * 4,
                -0.065 * dip, 0.055 * dip);
        Vec3 extended = primed.lerp(PUSH, thrust).add(-0.24 * thrust * (1 - thrust), 0, 0);
        float t = Math.max(0, age - IMPACT);
        // Absorb the push along the forearm first. The wrists relax slightly later.
        double recoil = recoilAt(t);
        double relax = recoilAt(t - 0.7f);
        float lower = ease(IMPACT + 5, POSE_LENGTH, age);
        return extended.add(0.06 * relax, -0.045 * relax, 0.15 * recoil)
                .lerp(REST, lower).add(0.4 * lower * (1 - lower), 0, 0);
    }

    private static double recoilAt(float ticks) {
        // One damped pulse with zero initial velocity and a longer settling tail.
        double t = Math.max(0, ticks) / 2.6;
        return t * t * Math.exp(2 * (1 - t));
    }

    private static float ease(float start, float end, float age) {
        float t = Mth.clamp((age - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
