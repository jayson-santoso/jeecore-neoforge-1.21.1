package net.sonflowers.jeecore.gene.terragolem.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.terragolem.TerragolemCarryPose;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemCarryInputPayload;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerragolemCarryClient {
    private static final int SHAKE_TICKS = 40;
    private static final Map<Integer, Carry> HELD = new HashMap<>();
    private static final Map<Integer, Integer> HOLDERS = new HashMap<>();
    private static InputConstants.Key pickupKey;

    private record Carry(int mobId, long startedAt, int limitTicks) {}

    private TerragolemCarryClient() {}

    public static void setCarry(int holderId, int mobId, int elapsedTicks, int limitTicks) {
        Carry previous = HELD.remove(holderId);
        if (previous != null) HOLDERS.remove(previous.mobId(), holderId);
        var level = Minecraft.getInstance().level;
        if (mobId < 0 || level == null) return;
        Integer oldHolder = HOLDERS.put(mobId, holderId);
        if (oldHolder != null) HELD.remove(oldHolder);
        HELD.put(holderId, new Carry(mobId, level.getGameTime() - elapsedTicks, limitTicks));
    }

    public static boolean isCarrying(Player player) {
        if (!player.level().isClientSide || !player.getOffhandItem().isEmpty()) return false;
        Carry carry = HELD.get(player.getId());
        return carry != null && player.level().getEntity(carry.mobId()) instanceof Mob mob && mob.isAlive();
    }

    public static Vec3 handShake(Player player, float partial) {
        Carry carry = HELD.get(player.getId());
        if (carry == null) return Vec3.ZERO;
        float elapsed = player.level().getGameTime() - carry.startedAt() + partial;
        float shakeElapsed = elapsed - (carry.limitTicks() - SHAKE_TICKS);
        if (shakeElapsed < 0) return Vec3.ZERO;
        float strength = Mth.lerp(Mth.clamp(shakeElapsed / SHAKE_TICKS, 0, 1), 0.3f, 1.0f);
        return new Vec3(Mth.sin(elapsed * 1.67f), Mth.sin(elapsed * 2.39f), Mth.cos(elapsed * 1.91f)).scale(strength);
    }

    public static float grabProgress(Player player, float partial) {
        Carry carry = HELD.get(player.getId());
        if (carry == null) return 1.0f;
        float ticks = player.level().getGameTime() - carry.startedAt() + partial;
        return Mth.clamp(ticks / 6.0f, 0.0f, 1.0f);
    }

    public static boolean suppressVanillaUse(Minecraft mc) {
        return pickupKey != null && mc.player != null && isCarrying(mc.player)
                && TerragolemPhysicalInput.isDown(mc, pickupKey);
    }

    public static void tryPickupAfterVanillaUse(Minecraft mc) {
        if (pickupKey != null || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()
                || mc.screen != null || !mc.isWindowActive() || mc.gameMode == null || mc.gameMode.isDestroying()
                || mc.player.isHandsBusy() || mc.player.isUsingItem() || !mc.player.getOffhandItem().isEmpty()
                || GeneHelper.getPlayerGene(mc.player) != Gene.TERRAGOLEM
                || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Mob mob)) return;
        InputConstants.Key key = mc.options.keyUse.getKey();
        if (!TerragolemPhysicalInput.isDown(mc, key)) return;
        pickupKey = key;
        PacketDistributor.sendToServer(new TerragolemCarryInputPayload(mob.getId()));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Pre event) {
        if (pickupKey == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            pickupKey = null;
            return;
        }
        boolean interrupted = !mc.isWindowActive() || mc.screen != null || !mc.player.isAlive();
        if (interrupted || !TerragolemPhysicalInput.isDown(mc, pickupKey)) {
            PacketDistributor.sendToServer(new TerragolemCarryInputPayload(interrupted
                    ? TerragolemCarryInputPayload.CANCEL : TerragolemCarryInputPayload.RELEASE));
            pickupKey = null;
        }
    }

    @SubscribeEvent
    public static void onUnload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        HELD.clear();
        HOLDERS.clear();
        pickupKey = null;
    }

    @SubscribeEvent
    public static void onMovementInput(MovementInputUpdateEvent event) {
        Player player = event.getEntity();
        if (player.onGround() && isCarrying(player)) event.getInput().jumping = false;
    }

    @SubscribeEvent
    public static void faceCarriedMobs(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        if (level == null || HOLDERS.isEmpty()) return;
        HOLDERS.forEach((mobId, holderId) -> {
            if (!(level.getEntity(mobId) instanceof Mob mob) || !mob.isAlive()
                    || !(level.getEntity(holderId) instanceof Player holder) || !holder.isAlive()) return;
            TerragolemCarryPose.faceOutward(mob, holder.getYRot());
        });
    }

    @SubscribeEvent
    public static void onRenderMob(RenderLivingEvent.Pre<?, ?> event) {
        if (!(event.getEntity() instanceof Mob mob)) return;
        Integer holderId = HOLDERS.get(mob.getId());
        if (holderId == null || !(mob.level().getEntity(holderId) instanceof Player holder) || !holder.isAlive()) return;
        float partial = event.getPartialTick();
        Vec3 anchor = TerragolemCarryPose.position(holder, mob, holder.getPosition(partial), holder.getViewYRot(partial));
        Vec3 offset = anchor.subtract(mob.getPosition(partial));
        event.getPoseStack().translate(offset.x, offset.y, offset.z);
    }
}
