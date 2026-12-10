package net.sonflowers.jeecore.gene.dryad.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.entity.DryadFruitCubeEntity;

public final class DryadFruitCubeRenderer extends EntityRenderer<DryadFruitCubeEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "dryad_fruit_cube"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            JeeCore.MOD_ID, "textures/entity/dryad_fruit_cube.png");
    private static final ResourceLocation SPLAT_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            JeeCore.MOD_ID, "textures/entity/dryad_fruit_splat.png");
    private static final int SPLAT_FRAMES = 6;
    private final ModelPart model;

    public DryadFruitCubeRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = context.bakeLayer(LAYER);
        shadowRadius = 0.15f;
        shadowStrength = 0.4f;
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        var fruit = mesh.getRoot().addOrReplaceChild("fruit", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-3, -6, -3, 6, 6, 6), PartPose.ZERO);
        var sepal = fruit.addOrReplaceChild("sepal", CubeListBuilder.create().texOffs(0, 14)
                .addBox(-1.5f, -1, -1.5f, 3, 1, 3), PartPose.offset(0, -6, 0));
        for (int i = 0; i < 4; i++) {
            sepal.addOrReplaceChild("leaf_" + i, CubeListBuilder.create().texOffs(14, 14)
                            .addBox(-1, -0.5f, 0.5f, 2, 1, 3),
                    PartPose.offsetAndRotation(0, -0.5f, 0, -0.12f, i * Mth.HALF_PI, 0));
        }
        sepal.addOrReplaceChild("stem", CubeListBuilder.create().texOffs(0, 22)
                        .addBox(-0.5f, -2, -0.5f, 1, 2, 1),
                PartPose.offsetAndRotation(0, -0.75f, 0, 0.14f, 0, -0.22f));
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void render(DryadFruitCubeEntity fruit, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        pose.pushPose();
        if (fruit.hasLanded()) {
            // Keep the base planted against the impact face and preserve volume as it deforms.
            pose.mulPose(fruit.impactFace().getRotation());
            float landingAge = fruit.landingAge(partialTick);
            renderSplat(pose.last(), buffers.getBuffer(splatRenderType()), light, landingAge);
            DryadPodAnimation.scale(pose, DryadPodAnimation.landingStretch(landingAge));
        } else {
            float age = fruit.flightAge(partialTick);
            var tumble = DryadPodAnimation.tumble(age, 0);
            var orientation = DryadThrowClient.flightOrientation(fruit, partialTick, tumble);
            float bounceAge = fruit.bounceAge(partialTick);
            if (bounceAge < DryadPodAnimation.LANDING_SETTLE_TICKS) {
                float blend = DryadPodAnimation.smooth((bounceAge - DryadFruitCubeEntity.BOUNCE_CONTACT_TICKS) / 3);
                pose.mulPose(fruit.impactFace().getRotation().slerp(orientation, blend));
                // Anchor the squash to the wall while compressing; smoothly return to a centered
                // airborne tumble after release. Scale along the impact normal before blending.
                pose.translate(0, -DryadFruitCubeEntity.SIZE / 2 * (1 - blend), 0);
                DryadPodAnimation.scale(pose, DryadPodAnimation.landingStretch(bounceAge));
                pose.translate(0, -DryadFruitCubeEntity.SIZE / 2 * blend, 0);
            } else {
                pose.mulPose(orientation);
                DryadPodAnimation.scale(pose, DryadThrowClient.flightStretch(fruit, partialTick));
                pose.translate(0, -DryadFruitCubeEntity.SIZE / 2, 0);
            }
        }
        pose.scale(1, -1, 1);
        model.render(pose, buffers.getBuffer(fruitRenderType()), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(fruit, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public Vec3 getRenderOffset(DryadFruitCubeEntity fruit, float partial) {
        return DryadThrowClient.flightOffset(fruit, partial);
    }

    static void renderHeld(ModelPart model, PoseStack pose, MultiBufferSource buffers, int light, float stretch) {
        DryadPodAnimation.scale(pose, stretch);
        pose.translate(0, -DryadFruitCubeEntity.SIZE / 2, 0);
        pose.scale(1, -1, 1);
        model.render(pose, buffers.getBuffer(fruitRenderType()), light, OverlayTexture.NO_OVERLAY);
    }

    static RenderType fruitRenderType() {
        return RenderType.entityCutoutNoCull(TEXTURE);
    }

    static RenderType splatRenderType() {
        return RenderType.entityCutoutNoCull(SPLAT_TEXTURE);
    }

    static void renderSplat(PoseStack.Pose pose, VertexConsumer buffer, int light, float age) {
        int frame = Math.min(Mth.floor(age), SPLAT_FRAMES - 1);
        float u0 = (float) frame / SPLAT_FRAMES;
        float u1 = (float) (frame + 1) / SPLAT_FRAMES;
        float halfSize = 0.52f;
        float surface = -0.012f;
        buffer.addVertex(pose.pose(), -halfSize, surface, -halfSize).setColor(-1).setUv(u0, 0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose.pose(), -halfSize, surface, halfSize).setColor(-1).setUv(u0, 1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose.pose(), halfSize, surface, halfSize).setColor(-1).setUv(u1, 1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        buffer.addVertex(pose.pose(), halfSize, surface, -halfSize).setColor(-1).setUv(u1, 0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(DryadFruitCubeEntity entity) {
        return TEXTURE;
    }
}
