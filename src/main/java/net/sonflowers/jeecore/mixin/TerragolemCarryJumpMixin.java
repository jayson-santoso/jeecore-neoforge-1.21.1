package net.sonflowers.jeecore.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemCarryManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class TerragolemCarryJumpMixin {
    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void jeecore$preventJumpWhileCarrying(CallbackInfo callback) {
        // Jump Boost adds velocity even when the jump-strength attribute is zero.
        if ((LivingEntity) (Object) this instanceof Player player && TerragolemCarryManager.isJumpLocked(player)) {
            callback.cancel();
        }
    }
}
