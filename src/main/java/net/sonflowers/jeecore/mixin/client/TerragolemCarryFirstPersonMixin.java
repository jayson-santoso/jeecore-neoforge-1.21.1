package net.sonflowers.jeecore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemCarryClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class TerragolemCarryFirstPersonMixin {
    @Invoker("renderPlayerArm")
    protected abstract void jeecore$renderPlayerArm(PoseStack pose, MultiBufferSource buffer, int light,
                                                   float equipProgress, float swing, HumanoidArm side);

    // Draw the carry arm even when vanilla selects only the main hand, such as with a loaded crossbow.
    @Inject(method = "renderHandsWithItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"))
    private void jeecore$showCarryArm(float partial, PoseStack pose, MultiBufferSource.BufferSource buffers,
                                     LocalPlayer player, int light, CallbackInfo callback) {
        if (player.isInvisible() || player.isScoping() || !TerragolemCarryClient.isCarrying(player)) return;
        pose.pushPose();
        HumanoidArm side = player.getMainArm().getOpposite();
        float hand = side == HumanoidArm.RIGHT ? 1.0f : -1.0f;
        float progress = TerragolemCarryClient.grabProgress(player, partial);
        float arrival = 0.42f;
        float riseRemaining = 1.0f - Math.min(progress / arrival, 1.0f);
        float corner = riseRemaining * riseRemaining * riseRemaining;
        float settle = Math.max((progress - arrival) / (1.0f - arrival), 0.0f);
        float bounce = Mth.sin(settle * Mth.TWO_PI) * (1.0f - settle) * (1.0f - settle);
        Vec3 shake = TerragolemCarryClient.handShake(player, partial);
        pose.translate(hand * 0.46f * corner + shake.x * 0.031,
                0.27 - 0.79f * corner + 0.105f * bounce + shake.y * 0.024,
                -0.11 + 0.16f * corner - 0.026f * bounce + shake.z * 0.012);
        pose.mulPose(Axis.XP.rotationDegrees(10.0f * corner - 5.0f * bounce));
        pose.mulPose(Axis.ZP.rotationDegrees(hand * (8.0f * corner - 3.0f * bounce)));
        jeecore$renderPlayerArm(pose, buffers, light, 0, 0, side);
        pose.popPose();
    }
}
