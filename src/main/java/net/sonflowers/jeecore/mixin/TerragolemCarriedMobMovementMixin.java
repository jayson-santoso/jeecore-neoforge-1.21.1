package net.sonflowers.jeecore.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemCarryManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class TerragolemCarriedMobMovementMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void jeecore$pauseCarriedMovement(MoverType type, Vec3 delta, CallbackInfo callback) {
        if ((Object) this instanceof Mob mob && TerragolemCarryManager.isCarried(mob)) callback.cancel();
    }
}
