package net.sonflowers.jeecore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.core.network.UseAbilityPayload;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionFlickAnimation;
import net.sonflowers.jeecore.gene.infernal.client.InfernalChargeVfxRenderer;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class InfernalIgnitionAttackMixin {
    @Shadow private int rightClickDelay;

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void jeecore$throwIgnitionFireball(CallbackInfo callback) {
        LocalPlayer player = ((Minecraft) (Object) this).player;
        if (player == null || player.isSpectator() || player.isUsingItem() || !player.getOffhandItem().isEmpty()
                || RageManager.isRaging(player.getUUID()) || !InfernalChargeVfxRenderer.isIgnitionArmed(player)) return;
        rightClickDelay = 4;
        PacketDistributor.sendToServer(new UseAbilityPayload(UseAbilityPayload.IGNITION_FIREBALL));
        callback.cancel();
    }

    @ModifyArg(method = {"startAttack", "continueAttack"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;swing(Lnet/minecraft/world/InteractionHand;)V"), index = 0)
    private InteractionHand jeecore$useIgnitionOffhand(InteractionHand hand) {
        LocalPlayer player = ((Minecraft) (Object) this).player;
        if (player == null || RageManager.isRaging(player.getUUID())
                || !InfernalChargeVfxRenderer.isIgnitionArmed(player)) return hand;
        IgnitionFlickAnimation.beginPunch(player);
        if (player.swingingArm == InteractionHand.MAIN_HAND) player.swinging = false;
        // The vanilla swing packet carries the same offhand motion to observers.
        return InteractionHand.OFF_HAND;
    }
}
