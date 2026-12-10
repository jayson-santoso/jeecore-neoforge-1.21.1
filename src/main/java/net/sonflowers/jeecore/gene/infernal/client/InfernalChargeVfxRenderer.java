package net.sonflowers.jeecore.gene.infernal.client;

import net.sonflowers.jeecore.gene.nimbus.client.WindRenderer;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.GeneDataAttachment;
import net.sonflowers.jeecore.core.gene.PlayerGeneData;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks armed state and renders launched-target and detonation effects for local and remote players.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public class InfernalChargeVfxRenderer {
    private static final Map<Integer, ActiveCharge> ACTIVE_CHARGES = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> REMOTE_ARMED_UNTIL = new HashMap<>();
    private static final int ACTIVE_TIMEOUT_TICKS = 150;
    private static ClientLevel chargeLevel;
    public static float screenShakeIntensity = 0.0f;
    public static float flashIntensity = 0.0f;
    public static float whiteFlashIntensity = 0.0f;

    private record ActiveCharge(long started) {}

    public static void prime(int entityId, Vec3 pos) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        syncChargeLevel(mc.level);
        ACTIVE_CHARGES.put(entityId, new ActiveCharge(mc.level.getGameTime()));
        triggerCamera(pos, 1.35f);
    }

    public static void detonate(int entityId, Vec3 pos, boolean timeout, boolean showFlash) {
        ACTIVE_CHARGES.remove(entityId);
        triggerCamera(pos, 1.05f);
        if (showFlash && timeout) {
            whiteFlashIntensity = Math.max(whiteFlashIntensity, 1.0f);
        }
    }

    private static void syncChargeLevel(ClientLevel current) {
        if (chargeLevel != current) {
            ACTIVE_CHARGES.clear();
            REMOTE_ARMED_UNTIL.clear();
            chargeLevel = current;
        }
    }

    @SubscribeEvent
    public static void tickLaunchedTargets(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        syncChargeLevel(mc.level);
        if (chargeLevel == null || mc.isPaused()) return;
        long tick = chargeLevel.getGameTime();
        REMOTE_ARMED_UNTIL.values().removeIf(expiry -> expiry < tick);
        if (ACTIVE_CHARGES.isEmpty()) return;
        ACTIVE_CHARGES.values().removeIf(charge -> tick - charge.started() >= ACTIVE_TIMEOUT_TICKS);
        for (int id : ACTIVE_CHARGES.keySet()) {
            Entity entity = chargeLevel.getEntity(id);
            if (entity == null || !entity.isAlive() || entity.onGround()) continue;
            Vec3 previous = entity.getPosition(0);
            Vec3 movement = entity.position().subtract(previous);
            double distance = movement.length();
            if (distance <= 0.04 || distance > 8) continue;
            Vec3 start = previous.add(0, entity.getBbHeight() * 0.52, 0);
            PounceTrailRenderer.spawnWake(mc, start, movement, distance, chargeLevel.random);
        }
    }

    @SubscribeEvent
    public static void renderLaunchedTargets(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        syncChargeLevel(mc.level);
        if (chargeLevel == null || ACTIVE_CHARGES.isEmpty()) return;
        long tick = chargeLevel.getGameTime();

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f matrix = event.getPoseStack().last().pose();
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer fireballs = buffers.getBuffer(PounceTrailRenderer.FLAME_TAIL);
        for (var entry : ACTIVE_CHARGES.entrySet()) {
            Entity entity = chargeLevel.getEntity(entry.getKey());
            if (entity == null || !entity.isAlive() || entity.onGround()) continue;
            if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == entity) continue;
            Vec3 center = entity.getPosition(partialTick).add(0, entity.getBbHeight() * 0.52, 0).subtract(camera);
            float age = tick - entry.getValue().started() + partialTick;
            Vec3 movement = entity.position().subtract(entity.getPosition(0));
            if (movement.lengthSqr() < 0.0025) movement = entity.getDeltaMovement();
            Vec3 direction = movement.lengthSqr() < 0.0025 ? entity.getLookAngle() : movement.normalize();
            double hitboxScale = Math.max(entity.getBbWidth() / 0.6, entity.getBbHeight() / 1.8);
            double spriteScale = 1.2 * hitboxScale;
            PounceTrailRenderer.drawFlameTail(fireballs, matrix, center.add(direction.scale(0.55 * spriteScale)),
                    direction, direction, movement.length(), spriteScale, age, entity.getId());
        }
        buffers.endBatch(PounceTrailRenderer.FLAME_TAIL);
    }

    public static void setRemoteArmedState(UUID playerId, boolean armed) {
        syncChargeLevel(Minecraft.getInstance().level);
        if (chargeLevel == null) return;
        if (armed) {
            // The server refreshes this while the charge is armed.
            REMOTE_ARMED_UNTIL.put(playerId, chargeLevel.getGameTime() + 15);
        } else {
            REMOTE_ARMED_UNTIL.remove(playerId);
        }
    }

    public static boolean isIgnitionArmed(Player player) {
        Minecraft minecraft = Minecraft.getInstance();
        syncChargeLevel(minecraft.level);
        if (chargeLevel == null || player.level() != chargeLevel || !player.isAlive()) return false;
        if (player != minecraft.player) {
            return REMOTE_ARMED_UNTIL.getOrDefault(player.getUUID(), -1L) >= chargeLevel.getGameTime();
        }
        PlayerGeneData data = player.getData(GeneDataAttachment.PLAYER_GENE_DATA);
        return data.getIgnitionCharge() >= data.getMaxIgnitionCharge();
    }

    private static void triggerCamera(Vec3 pos, float shake) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;

        double distance = mc.player.position().distanceTo(pos);
        float proximity = (float) Math.max(0.0, 1.0 - distance / 48.0);
        if (distance < 8.0) {
            proximity = Math.max(proximity, 0.9f);
        }
        if (proximity <= 0.0f) return;

        screenShakeIntensity = Math.max(screenShakeIntensity, shake * proximity);
        WindRenderer.screenShakeIntensity = Math.max(WindRenderer.screenShakeIntensity, 0.24f * proximity);
    }

}
