package net.sonflowers.jeecore.gene.nimbus.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.nimbus.NimbusGustRingAnimation;
import net.sonflowers.jeecore.gene.nimbus.server.NimbusGustManager;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** Three translucent square hoops, each assembled from four animated wind-streak sprites. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class NimbusGustChargeRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            JeeCore.MOD_ID, "textures/effect/nimbus_gust_ring_atlas.png");
    private static final Map<Integer, Charge> CHARGES = new HashMap<>();
    private static ClientLevel level;
    private record Face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int alphaA, int alphaB, int alphaC, int alphaD,
                        double distance, float u0, float u1, int variant) {}
    private static final class Charge {
        final long started;
        double ended = -1;
        float endProgress;
        Charge(long started) { this.started = started; }
    }
    private NimbusGustChargeRenderer() {}

    public static void setCharging(int entityId, boolean active, long started) {
        prune();
        if (level == null) return;
        if (active) {
            Charge current = CHARGES.get(entityId);
            if (current == null || current.started != started || current.ended >= 0)
                CHARGES.put(entityId, new Charge(started));
        } else {
            Charge charge = CHARGES.get(entityId);
            if (charge != null && charge.ended < 0) {
                charge.endProgress = progress(charge, level.getGameTime());
                charge.ended = level.getGameTime();
            }
        }
    }
    public static void clear() { CHARGES.clear(); level = null; }

    private static void prune() {
        ClientLevel current = Minecraft.getInstance().level;
        if (level != current) { CHARGES.clear(); level = current; }
        if (current == null) return;
        CHARGES.entrySet().removeIf(entry -> {
            var entity = current.getEntity(entry.getKey());
            Charge charge = entry.getValue();
            return !(entity instanceof Player player) || !player.isAlive()
                    || GeneHelper.getPlayerGene(player) != Gene.NIMBUS
                    || (charge.ended >= 0 && current.getGameTime() - charge.ended >= 5)
                    || current.getGameTime() - charge.started > NimbusGustManager.CHARGE_TICKS + 10;
        });
    }
    private static float progress(Charge charge, double now) {
        return Mth.clamp((float)((now - charge.started) / NimbusGustManager.CHARGE_TICKS), 0, 1);
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        prune();
        if (level == null || CHARGES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        double now = level.getGameTime() + partial;
        Vec3 camera = event.getCamera().getPosition();
        var faces = new ArrayList<Face>();
        var overlays = new ArrayList<Face>();
        for (var entry : CHARGES.entrySet()) {
            if (!(level.getEntity(entry.getKey()) instanceof Player player)) continue;
            Vec3 feet = player.getPosition(partial);
            if (!feet.closerThan(camera, 130)) continue;
            Charge state = entry.getValue();
            float charge = state.ended < 0 ? progress(state, now) : state.endProgress;
            float exit = state.ended < 0 ? 0 : Mth.clamp((float)(now - state.ended) / 5, 0, 1);
            boolean firstPerson = player == mc.player && mc.options.getCameraType().isFirstPerson();
            Vec3 center = feet.add(0, player.getBbHeight() * .52, 0);
            for (int ring = 0; ring < NimbusGustRingAnimation.RINGS; ring++) {
                var pose = NimbusGustRingAnimation.pose(ring, now - state.started, charge, exit,
                        NimbusGustManager.CHARGE_TICKS);
                if (pose.opacity() < .003) continue;
                double age = now - state.started;
                addFaces(faces, center, pose, feet, firstPerson, camera, 1, age, ring, charge);
                var halo = new NimbusGustRingAnimation.Pose(pose.radius() * (ring == 1 ? 1.005 : 1.015),
                        pose.halfHeight() * (ring == 1 ? 1.2 + .15 * charge * charge : 1.8 + .45 * charge * charge),
                        pose.rotation(), pose.tiltX(), pose.tiltZ(), pose.bob(), pose.opacity());
                addFaces(overlays, center, halo, feet, firstPerson, camera,
                        NimbusGustRingAnimation.glowStrength(charge), age, ring, charge);
            }
        }
        if (faces.isEmpty()) return;
        // Standard alpha preserves the PNG colors; sorting makes overlapping hoops readable.
        faces.sort(Comparator.comparingDouble(Face::distance).reversed());
        overlays.sort(Comparator.comparingDouble(Face::distance).reversed());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(NimbusGustRingShader::get);
        RenderSystem.setShaderTexture(0, TEXTURE);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        mc.getTextureManager().getTexture(TEXTURE).setFilter(false, false);
        try {
            Matrix4f matrix = event.getPoseStack().last().pose();
            // The faint overlay follows the same animation; no separate central glow is drawn.
            RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                    com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(NimbusGustRingShader::get);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            drawFaces(overlays, matrix, camera);
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            drawFaces(faces, matrix, camera);
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }
    }

    private static void addFaces(ArrayList<Face> faces, Vec3 center, NimbusGustRingAnimation.Pose pose,
                                 Vec3 feet, boolean firstPerson, Vec3 camera, double opacityScale,
                                 double age, int ring, double charge) {
        for (int side = 0; side < NimbusGustRingAnimation.SIDES; side++) {
            // Share one scrolling coordinate around the entire perimeter, including corners.
            for (int segment = 0; segment < 8; segment++) {
                double t0 = segment / 8.0, t1 = (segment + 1) / 8.0;
                if (ring == 1) {
                    // Keep the dedicated broad two-wisp silhouette intact on each large face.
                    addStrip(faces, center, pose, feet, firstPerson, camera, opacityScale,
                            age, ring, charge, side, t0, t1, t0, t1);
                    continue;
                }
                double start = NimbusGustRingAnimation.flow(side + t0, age, ring);
                double end = NimbusGustRingAnimation.flow(side + t1, age, ring);
                // Split precisely at sprite boundaries; never interpolate across a UV wrap.
                double boundary = Math.floor(start) + 1;
                if (boundary < end - 1e-8) {
                    double split = t0 + boundary - start;
                    addStrip(faces, center, pose, feet, firstPerson, camera, opacityScale,
                            age, ring, charge, side, t0, split, start, boundary);
                    addStrip(faces, center, pose, feet, firstPerson, camera, opacityScale,
                            age, ring, charge, side, split, t1, boundary, end);
                } else {
                    addStrip(faces, center, pose, feet, firstPerson, camera, opacityScale,
                            age, ring, charge, side, t0, t1, start, end);
                }
            }
        }
    }

    private static void addStrip(ArrayList<Face> faces, Vec3 center, NimbusGustRingAnimation.Pose pose,
                                 Vec3 feet, boolean firstPerson, Vec3 camera, double opacityScale,
                                 double age, int ring, double charge, int side,
                                 double t0, double t1, double materialStart, double materialEnd) {
        Vec3 a = flowingCorner(center, pose, side, t0, true, age, ring, charge);
        Vec3 b = flowingCorner(center, pose, side, t1, true, age, ring, charge);
        Vec3 c = flowingCorner(center, pose, side, t1, false, age, ring, charge);
        Vec3 d = flowingCorner(center, pose, side, t0, false, age, ring, charge);
        double distance = a.add(b).add(c).add(d).scale(.25).distanceToSqr(camera);
        double opacity = pose.opacity() * opacityScale;
        long tile = (long)Math.floor((materialStart + materialEnd) * .5);
        float u0 = (float)(materialStart - tile), u1 = (float)(materialEnd - tile);
        if (ring == 1) {
            // Mirror alternate faces so neighboring corners sample the exact same edge pixels.
            if ((side & 1) != 0) { u0 = 1 - u0; u1 = 1 - u1; }
            // Remove transparent horizontal padding and stretch the complete wisp to the corner.
            u0 = (1.5f + 29 * u0) / 32;
            u1 = (1.5f + 29 * u1) / 32;
        }
        faces.add(new Face(a, b, c, d, alpha(a, feet, opacity, firstPerson),
                alpha(b, feet, opacity, firstPerson), alpha(c, feet, opacity, firstPerson),
                alpha(d, feet, opacity, firstPerson), distance,
                u0, u1, ring == 1 ? 2 : Math.floorMod(tile, 2)));
    }

    private static void drawFaces(ArrayList<Face> faces, Matrix4f matrix, Vec3 camera) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (Face face : faces) {
            float u0 = (face.variant + face.u0) / 3f, u1 = (face.variant + face.u1) / 3f;
            float minV = face.variant == 2 ? 8.5f / 32 : 24.5f / 64;
            float maxV = face.variant == 2 ? 24.5f / 32 : 40.5f / 64;
            vertex(buffer, matrix, face.a.subtract(camera), u0, minV, face.alphaA);
            vertex(buffer, matrix, face.b.subtract(camera), u1, minV, face.alphaB);
            vertex(buffer, matrix, face.c.subtract(camera), u1, maxV, face.alphaC);
            vertex(buffer, matrix, face.d.subtract(camera), u0, maxV, face.alphaD);
        }
        MeshData mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static Vec3 flowingCorner(Vec3 center, NimbusGustRingAnimation.Pose pose, int side, double t,
                                      boolean top, double age, int ring, double charge) {
        // Shared full-width corner positions keep every side joined, including the large hoop.
        Vec3 start = corner(center, pose, side, top), end = corner(center, pose, side + 1, top);
        Vec3 point = start.lerp(end, t);
        double wave = NimbusGustRingAnimation.flutter(side + t, age, ring, charge);
        // Grow the wave with the ring so all sides still begin tiny at the torso.
        return point.add(0, wave * pose.halfHeight() * 2, 0);
    }
    private static Vec3 corner(Vec3 center, NimbusGustRingAnimation.Pose pose, int index, boolean top) {
        var point = NimbusGustRingAnimation.corner(pose, index, top);
        return center.add(point.x(), point.y(), point.z());
    }
    private static int alpha(Vec3 point, Vec3 feet, double opacity, boolean firstPerson) {
        double viewFade = firstPerson ? Math.clamp((1.4 - (point.y - feet.y)) / .45, 0, 1) : 1;
        return (int)(255 * opacity * viewFade);
    }
    private static void vertex(BufferBuilder buffer, Matrix4f matrix, Vec3 point, float u, float v, int alpha) {
        buffer.addVertex(matrix, (float)point.x, (float)point.y, (float)point.z)
                .setUv(u, v).setColor(255, 255, 255, alpha);
    }
}
