package net.sonflowers.jeecore.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemCarryClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class TerragolemCarryArmMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void jeecore$poseCarryArm(LivingEntity entity, float stride, float strideAmount, float age,
                                     float headYaw, float headPitch, CallbackInfo callback) {
        if (!(entity instanceof Player player) || !TerragolemCarryClient.isCarrying(player)) return;
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        boolean left = player.getMainArm() == HumanoidArm.RIGHT;
        ModelPart arm = left ? model.leftArm : model.rightArm;
        Vec3 shake = TerragolemCarryClient.handShake(player, age - player.tickCount);
        arm.xRot = -1.32f + (float) shake.y * 0.12f;
        arm.yRot = (left ? -0.22f : 0.22f) + (float) shake.x * 0.09f;
        arm.zRot = (left ? -0.08f : 0.08f) + (float) shake.z * 0.07f;
        (left ? model.leftSleeve : model.rightSleeve).copyFrom(arm);
    }
}
