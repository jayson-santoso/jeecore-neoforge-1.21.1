package net.sonflowers.jeecore.mixin.client;

import net.minecraft.client.Minecraft;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemCarryClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class TerragolemPickupUseMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void jeecore$keepHolding(CallbackInfo callback) {
        if (TerragolemCarryClient.suppressVanillaUse((Minecraft) (Object) this)) callback.cancel();
    }

    // Vanilla returns early when either hand consumes Use. Only the final return is a fallback.
    @Inject(method = "startUseItem", at = @At("TAIL"))
    private void jeecore$tryPickup(CallbackInfo callback) {
        TerragolemCarryClient.tryPickupAfterVanillaUse((Minecraft) (Object) this);
    }
}
