package net.sonflowers.jeecore.mixin.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.sonflowers.jeecore.gene.dryad.client.DryadThrowClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class DryadThrowArmMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void jeecore$poseThrowArm(LivingEntity entity, float stride, float strideAmount, float age,
                                      float headYaw, float headPitch, CallbackInfo callback) {
        if (!(entity instanceof Player player) || age < player.tickCount - 1) return;
        DryadThrowClient.Pose pose = DryadThrowClient.pose(player, age - player.tickCount);
        if (pose == null) return;

        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        boolean left = player.getMainArm().getOpposite() == HumanoidArm.LEFT;
        float side = left ? -1 : 1;
        ModelPart arm = left ? model.leftArm : model.rightArm;
        float forward = -1.44f - 0.58f * pose.reach() - 0.45f * Mth.sin(Mth.PI * pose.follow());
        arm.xRot = Mth.lerp(pose.lift(), arm.xRot, forward + headPitch * Mth.DEG_TO_RAD);
        arm.yRot = Mth.lerp(pose.lift(), arm.yRot,
                headYaw * Mth.DEG_TO_RAD + side * (0.46f - 0.36f * pose.reach()));
        arm.zRot = Mth.lerp(pose.lift(), arm.zRot, side * (0.23f - 0.18f * pose.reach()));
        (left ? model.leftSleeve : model.rightSleeve).copyFrom(arm);
    }
}
