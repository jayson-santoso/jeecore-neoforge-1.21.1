package net.sonflowers.jeecore.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionFireballAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class InfernalFireballThrowPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void jeecore$throwFireball(LivingEntity entity, float limbSwing, float limbAmount, float age,
                                      float headYaw, float headPitch, CallbackInfo callback) {
        if (!(entity instanceof Player player)) return;
        float throwProgress = IgnitionFireballAnimation.progress(player);
        if (throwProgress < 0) return;
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        boolean right = player.getMainArm() == HumanoidArm.LEFT;
        var arm = right ? model.rightArm : model.leftArm;
        var sleeve = right ? model.rightSleeve : model.leftSleeve;
        float lift = Mth.clamp(throwProgress / 0.16f, 0, 1);
        float followThrough = 1 - Mth.clamp((throwProgress - 0.33f) / 0.67f, 0, 1);
        float amount = lift * followThrough;
        arm.xRot = Mth.lerp(amount, arm.xRot, -1.65f + player.getXRot() * Mth.DEG_TO_RAD * 0.65f);
        arm.yRot += (right ? 0.22f : -0.22f) * amount;
        arm.zRot += (right ? 0.12f : -0.12f) * amount;
        sleeve.copyFrom(arm);
    }
}
