package net.sonflowers.jeecore.mixin;

import net.minecraft.world.entity.Mob;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemCarryManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class TerragolemCarriedMobAiMixin {
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void jeecore$pauseCarriedAi(CallbackInfo callback) {
        if (TerragolemCarryManager.isCarried((Mob) (Object) this)) callback.cancel();
    }
}
