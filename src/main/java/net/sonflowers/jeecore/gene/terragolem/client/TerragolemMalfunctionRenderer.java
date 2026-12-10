package net.sonflowers.jeecore.gene.terragolem.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.sonflowers.jeecore.core.registry.ModMobEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.*;

/**
 * Maintains client overheating effects for the owner and tracking observers.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerragolemMalfunctionRenderer {
    private static final RandomSource RANDOM = RandomSource.create();
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final List<Particle> PARTICLES = new ArrayList<>();
    private static ClientLevel level;
    private static class State {
        float heat;
        long timeoutEnd;
        boolean wasOverheated;
    }
    private static class Particle {
        final UUID owner;
        Vec3 position, previous, velocity;
        final int lifetime;
        final float width, height, phase, frequency, speedVariation;
        int age;
        Particle(UUID owner, Vec3 position, Vec3 velocity) {
            this.owner = owner;
            this.position = this.previous = position;
            speedVariation = 0.82f + RANDOM.nextFloat() * 0.36f;
            this.velocity = velocity.scale(speedVariation);
            lifetime = 8 + RANDOM.nextInt(8);
            width = 0.018f + RANDOM.nextFloat() * 0.025f;
            height = width * (0.60f + RANDOM.nextFloat() * 0.75f);
            phase = RANDOM.nextFloat() * (float) Math.PI * 2;
            frequency = 0.40f + RANDOM.nextFloat() * 0.35f;
        }
        boolean tick() {
            previous = position;
            position = position.add(velocity);
            velocity = velocity.scale(0.94).add(
                    Math.sin(phase + age * frequency) * 0.01,
                    0.0006 * speedVariation,
                    Math.cos(phase + age * frequency * 0.8) * 0.01);
            return ++age < lifetime;
        }
    }

    private static void ensureLevel() {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != level) {
            STATES.clear(); PARTICLES.clear(); level = current;
        }
    }

    public static void update(UUID player, float heat, int timeoutTicks) {
        ensureLevel();
        if (level == null) return;
        State state = STATES.computeIfAbsent(player, ignored -> new State());
        if (heat >= 0) state.heat = Math.max(0, Math.min(1, heat));
        if (timeoutTicks > 0) {
            state.timeoutEnd = level.getGameTime() + timeoutTicks;
            PARTICLES.removeIf(particle -> particle.owner.equals(player));
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        ensureLevel();
        if (level == null || Minecraft.getInstance().isPaused()) return;
        PARTICLES.removeIf(p -> !p.tick());
        long now = level.getGameTime();
        // Full effect synchronization also supports observers who arrive midway through
        // overheating.
        for (Player player : level.players()) {
            if (player.hasEffect(ModMobEffects.OVERHEATED)) STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
        }
        STATES.entrySet().removeIf(entry -> {
            Player player = level.getPlayerByUUID(entry.getKey());
            State state = entry.getValue();
            if (player == null || !player.isAlive()) return true;
            boolean timeout = now < state.timeoutEnd;
            boolean overheated = player.hasEffect(ModMobEffects.OVERHEATED);
            if (overheated && !state.wasOverheated) {
                PARTICLES.removeIf(particle -> particle.owner.equals(entry.getKey()));
            }
            state.wasOverheated = overheated;
            float heat = overheated ? Math.max(0.75f, state.heat) : state.heat;
            if (heat <= 0 && !timeout) return true;
            if (!timeout && !player.isInvisible() && now % 3 == 0
                    && (overheated || RANDOM.nextFloat() < heat)) {
                for (int i = 0; i < 3; i++) {
                    double angle = RANDOM.nextDouble() * Math.PI * 2;
                    Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                    Vec3 pos = player.position().add(radial.scale(0.25 + RANDOM.nextDouble() * 0.2))
                            .add(0, 0.15 + RANDOM.nextDouble() * player.getBbHeight(), 0);
                    double vertical = 0.25 + RANDOM.nextDouble() * 0.7;
                    double horizontal = Math.sqrt(1 - vertical * vertical);
                    double speed = 0.045 + RANDOM.nextDouble() * 0.07;
                    Vec3 motion = new Vec3(radial.x * horizontal, vertical, radial.z * horizontal).scale(speed);
                    if (PARTICLES.size() < 512) PARTICLES.add(new Particle(entry.getKey(), pos, motion));
                }
            }
            if (timeout && now % 16 == 0) {
                Vec3 face = player.getEyePosition().add(player.getLookAngle().scale(0.3));
                level.addParticle(ParticleTypes.ANGRY_VILLAGER,
                        face.x + (RANDOM.nextDouble() - 0.5) * 0.6,
                        face.y + 0.2 + RANDOM.nextDouble() * 0.25,
                        face.z + (RANDOM.nextDouble() - 0.5) * 0.6, 0, 0, 0);
            }
            if (!timeout && heat >= 0.75f && !player.isInvisible() && now % 6 == 0) {
                double angle = RANDOM.nextDouble() * Math.PI * 2;
                Vec3 radial = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                Vec3 pos = player.position().add(radial.scale(0.28 + RANDOM.nextDouble() * 0.2))
                        .add(0, 0.2 + RANDOM.nextDouble() * player.getBbHeight() * 0.55, 0);
                level.addParticle(ParticleTypes.FLAME, pos.x, pos.y, pos.z,
                        radial.x * 0.012, 0.015 + RANDOM.nextDouble() * 0.03, radial.z * 0.012);
            }
            if (!TerragolemReadyUpRenderer.isHeld(entry.getKey()) && now % 3 == 0
                    && (timeout || overheated || RANDOM.nextFloat() < heat)) {
                TerragolemRepairSparkRenderer.spawnHeatSmoke(player, now, timeout || overheated ? 1.0f : heat);
            }
            return false;
        });
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || PARTICLES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        RenderSystem.enableBlend(); RenderSystem.enableDepthTest(); RenderSystem.disableCull();
        RenderSystem.depthMask(false); RenderSystem.setShader(GameRenderer::getPositionColorShader);
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vector3f left = event.getCamera().getLeftVector(), up = event.getCamera().getUpVector();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Particle p : PARTICLES) {
            Vec3 pos = p.previous.lerp(p.position, partial);
            if (mc.options.getCameraType().isFirstPerson() && camera.distanceToSqr(pos) < 0.3) continue;
            float age = p.age + partial;
            float life = Math.max(0, 1 - age / p.lifetime);
            float phase = p.phase + age * p.frequency;
            float flutter = 0.85f + 0.14f * Mth.sin(phase) + 0.10f * Mth.sin(phase * 2.37f + 1.1f);
            int alpha = (int) (230 * life * flutter);
            float width = p.width * flutter;
            float height = p.height * flutter * (0.9f + 0.1f * Mth.sin(phase * 0.7f));
            renderLayeredFlame(buffer, pose.last().pose(), pos, left, up, width, height, alpha, phase);
        }
        MeshData mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc(); RenderSystem.depthMask(true); RenderSystem.enableCull();
        pose.popPose();
    }

    private static void renderLayeredFlame(BufferBuilder buffer, Matrix4f matrix, Vec3 pos,
                                          Vector3f left, Vector3f up, float width, float height, int alpha, float phase) {
        // Additive nested rectangles: diffuse orange glow, flame body, yellow heat, white-hot core.
        float pulse = 0.9f + 0.14f * Mth.sin(phase * 1.6f);
        rectangle(buffer, matrix, pos, left, up, width * 2.5f, height * 2.1f, (int) (alpha * 0.12f), 255, 72, 8);
        rectangle(buffer, matrix, pos, left, up, width * 1.55f, height * 1.45f, (int) (alpha * 0.32f), 255, 118, 16);
        rectangle(buffer, matrix, pos, left, up, width, height, (int) (alpha * 0.85f), 255, 165, 35);
        Vec3 core = pos.add(left.x() * width * Mth.sin(phase) * 0.18,
                left.y() * width * Mth.sin(phase) * 0.18, left.z() * width * Mth.sin(phase) * 0.18);
        rectangle(buffer, matrix, core, left, up, width * 0.62f * pulse, height * 0.65f,
                (int) (alpha * 0.95f), 255, 228, 132);
        rectangle(buffer, matrix, core, left, up, width * 0.35f * pulse, height * 0.36f * pulse,
                alpha, 255, 252, 232);
    }

    private static void rectangle(BufferBuilder b, Matrix4f m, Vec3 pos, Vector3f l, Vector3f u,
                                  float w, float h, int a, int r, int g, int blue) {
        a = Mth.clamp(a, 0, 255);
        if (a == 0) return;
        float x = (float) pos.x, y = (float) pos.y, z = (float) pos.z;
        b.addVertex(m, x - l.x()*w - u.x()*h, y - l.y()*w - u.y()*h, z - l.z()*w - u.z()*h).setColor(r,g,blue,a);
        b.addVertex(m, x + l.x()*w - u.x()*h, y + l.y()*w - u.y()*h, z + l.z()*w - u.z()*h).setColor(r,g,blue,a);
        b.addVertex(m, x + l.x()*w + u.x()*h, y + l.y()*w + u.y()*h, z + l.z()*w + u.z()*h).setColor(r,g,blue,a);
        b.addVertex(m, x - l.x()*w + u.x()*h, y - l.y()*w + u.y()*h, z - l.z()*w + u.z()*h).setColor(r,g,blue,a);
    }
}
