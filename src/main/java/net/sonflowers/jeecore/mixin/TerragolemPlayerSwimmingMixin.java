package net.sonflowers.jeecore.mixin;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.sonflowers.jeecore.gene.terragolem.TerragolemWaterMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class TerragolemPlayerSwimmingMixin {
    @Inject(method = "updateSwimming", at = @At("HEAD"), cancellable = true)
    private void jeecore$preventSwimming(CallbackInfo callback) {
        Player player = (Player) (Object) this;
        if (!TerragolemWaterMovement.isTerragolem(player)) return;
        player.setSwimming(false);
        if (player.isFallFlying() && TerragolemWaterMovement.usesGroundMovement(player)) player.stopFallFlying();
        callback.cancel();
    }

    @ModifyArg(method = "updatePlayerPose", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;setPose(Lnet/minecraft/world/entity/Pose;)V"))
    private Pose jeecore$preventWaterCrawling(Pose pose) {
        Player player = (Player) (Object) this;
        // Vanilla can select the swim-shaped crawl pose even with the swimming flag off.
        return pose == Pose.SWIMMING && player.isInWater() && TerragolemWaterMovement.isTerragolem(player)
                ? Pose.CROUCHING : pose;
    }
}
