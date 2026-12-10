package net.sonflowers.jeecore.gene.dryad.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.DryadFruitFlight;
import net.sonflowers.jeecore.gene.dryad.entity.DryadSporeEntity;

/**
 * Renders synchronized Dryad spore entities on the client, including their blink state.
 */
public final class DryadSporeRenderer extends EntityRenderer<DryadSporeEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            JeeCore.MOD_ID, "textures/entity/dryad_spore.png");
    private final DryadSporeModel model;

    public DryadSporeRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new DryadSporeModel(context.bakeLayer(DryadSporeModel.LAYER));
        shadowRadius = 0.18f;
        shadowStrength = 0.3f;
    }

    @Override
    public void render(DryadSporeEntity spore, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        boolean hidden = spore.isBlinkHidden();
        shadowRadius = hidden ? 0 : 0.18f;
        if (hidden) return;
        float age = spore.getSporeAge() + partialTick;
        float phase = (spore.getUUID().hashCode() & 255) / 255.0f;
        float remaining = DryadSporeEntity.LIFETIME_TICKS - age;
        float scale = 1.5f * Mth.clamp(remaining / 40.0f, 0.2f, 1.0f);
        pose.pushPose();
        if (spore.hasLanded()) {
            float landingAge = spore.landingAge(partialTick);
            float settle = DryadPodAnimation.smooth(landingAge / DryadPodAnimation.LANDING_SETTLE_TICKS);
            float impactAge = Math.max(0, age - landingAge);
            float stretch = Mth.lerp(0.52f, 1, DryadPodAnimation.landingStretch(landingAge));
            float bob = Mth.sin(age * 0.09f + phase * Mth.TWO_PI) * 0.04f * settle;
            pose.translate(0, 0.30 + bob + 0.17f * (stretch - 1), 0);
            var idle = Axis.YP.rotationDegrees(DryadPodAnimation.tumbleYaw(impactAge, phase * 360))
                    .rotateY(landingAge * 0.035f);
            var impact = DryadPodAnimation.tumble(impactAge, phase * 360);
            pose.mulPose(impact.slerp(idle, DryadPodAnimation.smooth(landingAge / 2.5f)));
            DryadPodAnimation.scale(pose, stretch);
        } else {
            pose.translate(0, 0.30, 0);
            pose.mulPose(DryadPodAnimation.tumble(age, phase * 360));
            DryadPodAnimation.scale(pose, launchStretch(age));
        }
        pose.scale(scale, -scale, scale);
        model.render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light,
                OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT);
        pose.popPose();
        super.render(spore, yaw, partialTick, pose, buffers, light);
    }

    private static float launchStretch(float age) {
        if (age < 2) return Mth.lerp(DryadPodAnimation.smooth(age / 2), 0.68f, DryadFruitFlight.RELEASE_STRETCH);
        return Mth.lerp(DryadPodAnimation.smooth((age - 2) / 3), DryadFruitFlight.RELEASE_STRETCH, 1);
    }

    @Override
    public ResourceLocation getTextureLocation(DryadSporeEntity entity) {
        return TEXTURE;
    }
}
