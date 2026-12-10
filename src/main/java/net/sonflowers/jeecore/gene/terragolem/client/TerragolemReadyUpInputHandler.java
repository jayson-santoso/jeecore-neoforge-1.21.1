package net.sonflowers.jeecore.gene.terragolem.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.KeyBindings;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.registry.ModItems;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemAbilityInputPayload;
import net.sonflowers.jeecore.gene.terragolem.network.TerragolemJumpPayload;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemReadyUpManager;

import static net.sonflowers.jeecore.gene.terragolem.network.TerragolemAbilityInputPayload.*;

/** Sends ability key transitions, tracks jumps, and forwards held fuel use. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public class TerragolemReadyUpInputHandler {
    private static InputConstants.Key primaryHeld;
    private static InputConstants.Key secondaryHeld;

    static boolean isPrimaryHeld() {
        return primaryHeld != null;
    }

    static boolean isSecondaryHeld() {
        return secondaryHeld != null;
    }

    public static void updateAbilityKeys(Minecraft minecraft, boolean terragolem) {
        if (!terragolem) {
            if (primaryHeld != null && minecraft.player != null) {
                TerragolemBeamSounds.stopChargeLayer(minecraft.player.getUUID());
            }
            if (secondaryHeld != null && minecraft.player != null) {
                TerragolemBeamSounds.stopSecondaryBeam(minecraft.player.getUUID());
            }
            primaryHeld = secondaryHeld = null;
            return;
        }
        boolean alternativePressed = consumeClicks(KeyBindings.ALTERNATIVE_ABILITY);
        boolean primaryPressed = consumeClicks(KeyBindings.PRIMARY_ABILITY);
        boolean secondaryPressed = consumeClicks(KeyBindings.SECONDARY_ABILITY);
        if (!minecraft.player.isAlive() || minecraft.player.isSpectator()
                || minecraft.screen != null || !minecraft.isWindowActive()) {
            if (primaryHeld != null) send(PRIMARY_CANCEL);
            if (secondaryHeld != null) send(SECONDARY_RELEASE);
            primaryHeld = secondaryHeld = null;
            return;
        }

        primaryHeld = updateHold(minecraft, KeyBindings.PRIMARY_ABILITY, primaryPressed,
                primaryHeld, PRIMARY_PRESS, PRIMARY_RELEASE);
        secondaryHeld = updateHold(minecraft, KeyBindings.SECONDARY_ABILITY, secondaryPressed,
                secondaryHeld, SECONDARY_PRESS, SECONDARY_RELEASE);
        if (alternativePressed) send(ALTERNATIVE_PRESS);
    }

    private static InputConstants.Key updateHold(Minecraft minecraft, KeyMapping mapping, boolean pressed,
                                                  InputConstants.Key held, int pressAction, int releaseAction) {
        if (held != null) {
            if (TerragolemPhysicalInput.isDown(minecraft, held)) return held;
            send(releaseAction);
        } else if (pressed) {
            InputConstants.Key key = mapping.getKey();
            send(pressAction);
            if (TerragolemPhysicalInput.isDown(minecraft, key)) return key;
            send(releaseAction);
        }
        return null;
    }

    private static boolean consumeClicks(KeyMapping key) {
        boolean pressed = key.consumeClick();
        while (key.consumeClick()) pressed = true;
        return pressed;
    }

    private static void send(int action) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            if (action == PRIMARY_RELEASE || action == PRIMARY_CANCEL) {
                TerragolemBeamSounds.stopChargeLayer(player.getUUID());
            } else if (action == SECONDARY_RELEASE) {
                TerragolemBeamSounds.stopSecondaryBeam(player.getUUID());
            }
        }
        PacketDistributor.sendToServer(new TerragolemAbilityInputPayload(action));
    }

    @SubscribeEvent
    public static void onActualPlayerJump(LivingEvent.LivingJumpEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && event.getEntity() == player && player.onGround()
                && GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM) {
            PacketDistributor.sendToServer(new TerragolemJumpPayload());
        }
    }

    @SubscribeEvent
    public static void onChargeMovementInput(MovementInputUpdateEvent event) {
        if (!TerragolemReadyUpRenderer.isReadyUp(event.getEntity().getUUID())) return;
        event.getEntity().setSprinting(false);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!event.getLevel().isClientSide()) return;
        primaryHeld = secondaryHeld = null;
        TerragolemReadyUpRenderer.resetAll();
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player) return;
        if (!mc.player.isAlive()) {
            TerragolemReadyUpRenderer.reset(mc.player.getUUID());
            return;
        }
        if (TerragolemReadyUpRenderer.isReadyUp(mc.player.getUUID())) {
            var motion = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(TerragolemReadyUpManager.limitChargeMotion(motion));
            mc.player.setSprinting(false);
        }
        // Continue routing powered coal through normal item use while Secondary is held.
        if (mc.screen != null || mc.gameMode == null || mc.player.isSpectator()
                || mc.player.isUsingItem() || mc.player.tickCount % 4 != 0
                || !TerragolemReadyUpRenderer.isHeld(mc.player.getUUID())
                || !mc.player.getFoodData().needsFood()
                || secondaryHeld == null || !TerragolemPhysicalInput.isDown(mc, secondaryHeld)) return;
        for (InteractionHand hand : InteractionHand.values()) {
            var stack = mc.player.getItemInHand(hand);
            if (stack.is(ModItems.POWERED_COAL.get()) && !mc.player.getCooldowns().isOnCooldown(stack.getItem())) {
                mc.gameMode.useItem(mc.player, hand);
                break;
            }
        }
    }
}
