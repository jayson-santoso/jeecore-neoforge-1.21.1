package net.sonflowers.jeecore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Items;
import net.sonflowers.jeecore.gene.infernal.client.InfernalChargeVfxRenderer;
import net.sonflowers.jeecore.gene.infernal.client.InfernalIgnitionArmLayer;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionFlickAnimation;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionFireballAnimation;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class InfernalIgnitionFirstPersonMixin {
    @Invoker("renderPlayerArm")
    protected abstract void jeecore$renderIgnitionArm(PoseStack pose, MultiBufferSource buffers, int light,
                                                     float equipProgress, float swing, HumanoidArm side);

    @Inject(method = "renderHandsWithItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"))
    private void jeecore$showArmedOffhand(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffers,
                                          LocalPlayer player, int light, CallbackInfo callback) {
        if (player.isInvisible() || player.isSpectator() || player.isScoping() || RageManager.isRaging(player.getUUID())) return;
        float punch = IgnitionFlickAnimation.punchProgress(player);
        float throwProgress = IgnitionFireballAnimation.progress(player);
        var flick = IgnitionFlickAnimation.active();
        if (throwProgress < 0 && punch < 0 && flick == null && !InfernalChargeVfxRenderer.isIgnitionArmed(player)) return;
        // A two-handed map already draws the offhand on its own.
        if (throwProgress < 0 && punch < 0 && player.getMainHandItem().is(Items.FILLED_MAP) && player.getOffhandItem().isEmpty()) return;

        HumanoidArm side = player.getMainArm().getOpposite();
        float hand = side == HumanoidArm.RIGHT ? 1 : -1;
        pose.pushPose();
        if (throwProgress >= 0) {
            float lift = Mth.clamp(throwProgress / 0.14f, 0, 1);
            float release = Mth.clamp((throwProgress - 0.10f) / 0.20f, 0, 1);
            float lower = Mth.clamp((throwProgress - 0.38f) / 0.62f, 0, 1);
            float recoil = Mth.sin(Mth.PI * Mth.clamp((throwProgress - 0.26f) / 0.42f, 0, 1));
            pose.translate(hand * (0.46f - 0.30f * release), -0.40f + 0.27f * lift - 0.56f * lower,
                    -0.92f - 0.46f * release + 0.21f * recoil);
            pose.mulPose(Axis.XP.rotationDegrees(-41 - 44 * release + 38 * recoil));
            pose.mulPose(Axis.YP.rotationDegrees(hand * (22 - 32 * release)));
            pose.mulPose(Axis.ZP.rotationDegrees(hand * (19 * lift - 25 * release)));
            InfernalIgnitionArmLayer.renderFirstPersonFireArm(pose, buffers, light, player,
                    side == HumanoidArm.RIGHT, partialTick, throwProgress < 0.35f);
            pose.popPose();
            return;
        } else if (punch >= 0) {
            float impact = 0.28f;
            float windup = Mth.sin(Mth.PI * Mth.clamp(punch / 0.14f, 0, 1));
            float extension = Mth.clamp((punch - 0.07f) / (impact - 0.07f), 0, 1);
            float recovery = Mth.clamp((punch - impact) / (1 - impact), 0, 1);
            float thrust = extension * extension * (1 - recovery * recovery * (3 - 2 * recovery));

            // The shock travels back through the arm at full extension and dies out during recovery.
            float shock = Mth.clamp((punch - impact) / 0.45f, 0, 1);
            float damping = (1 - shock) * (1 - shock);
            float shake = Mth.sin(shock * Mth.TWO_PI * 2.25f) * damping;
            float recoil = Mth.sin(shock * Mth.PI) * damping;
            pose.translate(hand * (0.48f - 0.37f * thrust + 0.055f * windup + 0.10f * shake),
                    -0.39f + 0.27f * thrust - 0.035f * windup - 0.085f * shake,
                    -0.94f + 0.14f * windup - 0.57f * thrust + 0.48f * recoil);
            pose.mulPose(Axis.YP.rotationDegrees(hand * (-13 + 10 * thrust)));
            pose.mulPose(Axis.XP.rotationDegrees(-62 - 22 * thrust + 16 * recoil + 9 * shake));
            pose.mulPose(Axis.ZP.rotationDegrees(hand * (7 + 11 * shake)));
            InfernalIgnitionArmLayer.renderFirstPersonFireArm(pose, buffers, light, player,
                    side == HumanoidArm.RIGHT, partialTick, true);
            pose.popPose();
            return;
        } else if (flick == null) {
            pose.translate(0, 0.20f, 0);
        } else {
            float age = flick.age(player);
            float rise = Mth.clamp(age / 1.25f, 0, 1);
            float drop = flick.ignited() ? 0 : Mth.clamp((age - 3.25f) / 3, 0, 1);
            float snap = Mth.sin(Mth.PI * Mth.clamp((age - 0.45f) / 3.8f, 0, 1));
            pose.translate(-hand * 0.14f * snap, -0.34f + 0.54f * rise - 0.60f * drop + 0.13f * snap, -0.10f * snap);
            pose.mulPose(Axis.ZP.rotationDegrees(hand * -21 * snap));
            pose.mulPose(Axis.XP.rotationDegrees(-15 * snap));
        }
        jeecore$renderIgnitionArm(pose, buffers, light, 0, 0, side);
        pose.popPose();
    }
}
