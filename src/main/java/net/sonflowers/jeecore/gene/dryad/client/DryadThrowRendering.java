package net.sonflowers.jeecore.gene.dryad.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.DryadFruitFlight;
import org.joml.Quaternionf;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class DryadThrowRendering {
    private static final RenderType LANDING_MARKER = RenderType.entityTranslucentEmissive(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/entity/terragolem/shockwave/ring.png"), false);
    // Use the third frame of the six vertically stacked shockwave sprites.
    private static final float RING_V0 = 2 / 6.0f;
    private static final float RING_V1 = 3 / 6.0f;
    private static ModelPart fruitModel;

    private DryadThrowRendering() {}

    @SubscribeEvent
    public static void hideOffhandItem(RenderHandEvent event) {
        Player player = Minecraft.getInstance().player;
        if (player != null && event.getHand() == InteractionHand.OFF_HAND
                && DryadThrowClient.pose(player, event.getPartialTick()) != null) {
            event.setCanceled(true);
        }
    }

    public static void renderFirstPersonArm(LocalPlayer player, float partial, PoseStack stack,
                                            MultiBufferSource buffers, int light) {
        DryadThrowClient.Pose animation = DryadThrowClient.pose(player, partial);
        if (animation == null || player.isScoping()) return;
        HumanoidArm hand = player.getMainArm().getOpposite();
        float side = hand == HumanoidArm.LEFT ? -1 : 1;
        Vec3 eye = player.getEyePosition(partial);
        Vec3 look = player.getViewVector(partial);
        Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(partial) + 90);
        Vec3 up = right.cross(look);
        Vec3 fruit = DryadThrowClient.heldPoint(player, animation, partial).subtract(eye);
        Vec3 palm = new Vec3(fruit.dot(right), fruit.dot(up) - 0.12 * animation.stretch(), -fruit.dot(look))
                .add(side * animation.follow() * 0.26, -0.23 * animation.follow(), 0.31 * animation.follow());
        Vec3 direction = palm.subtract(new Vec3(side * 0.78, -0.86, -0.19)).normalize();

        renderFirstPersonSkinArm(player, hand, stack, buffers, light, palm, direction);
    }

    static void renderFirstPersonSkinArm(LocalPlayer player, HumanoidArm hand, PoseStack stack,
                                         MultiBufferSource buffers, int light, Vec3 palm, Vec3 direction) {
        PlayerRenderer renderer = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        var model = renderer.getModel();
        boolean left = hand == HumanoidArm.LEFT;
        float side = left ? -1 : 1;
        ModelPart arm = left ? model.leftArm : model.rightArm;
        ModelPart sleeve = left ? model.leftSleeve : model.rightSleeve;
        PlayerModelPart sleeveSetting = left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE;
        PartPose armPose = arm.storePose();
        PartPose sleevePose = sleeve.storePose();
        boolean armVisible = arm.visible;
        boolean sleeveVisible = sleeve.visible;

        stack.pushPose();
        positionFirstPersonArm(stack, side, palm, direction);
        arm.loadPose(PartPose.ZERO);
        sleeve.loadPose(PartPose.ZERO);
        arm.visible = true;
        sleeve.visible = player.isModelPartShown(sleeveSetting);
        var skin = player.getSkin().texture();
        arm.render(stack, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        sleeve.render(stack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        arm.loadPose(armPose);
        sleeve.loadPose(sleevePose);
        arm.visible = armVisible;
        sleeve.visible = sleeveVisible;
        stack.popPose();
    }

    static void positionFirstPersonArm(PoseStack stack, float side, Vec3 palm, Vec3 direction) {
        stack.translate(palm.x, palm.y, palm.z);
        stack.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) direction.x, (float) direction.y, (float) direction.z));
        stack.translate(-side * 0.035, -0.55, 0);
    }

    @SubscribeEvent
    public static void renderHeldFruit(RenderPlayerEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.getCameraType().isFirstPerson() && player == minecraft.getCameraEntity()) return;
        float partial = event.getPartialTick();
        DryadThrowClient.Pose pose = DryadThrowClient.pose(player, partial);
        if (pose != null && pose.hasFruit()) {
            Vec3 origin = player.getPosition(partial).add(event.getRenderer().getRenderOffset(player, partial));
            renderFruit(player, pose, partial, origin, event.getPoseStack(),
                    event.getMultiBufferSource(), event.getPackedLight(), null);
        }
    }

    @SubscribeEvent
    public static void renderFirstPersonFruitAndGuide(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null || player != event.getCamera().getEntity() || !minecraft.options.getCameraType().isFirstPerson()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        if (player instanceof LocalPlayer local && DryadSnareCastRendering.isCasting(local, partial)) return;
        DryadThrowClient.Pose pose = DryadThrowClient.pose(player, partial);
        if (pose == null || !pose.hasFruit()) return;

        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        renderFruit(player, pose, partial, camera, event.getPoseStack(), buffers,
                LevelRenderer.getLightColor(player.level(), player.blockPosition().above()),
                event.getCamera().rotation());
        if (DryadThrowClient.isAiming(player)) {
            PoseStack stack = event.getPoseStack();
            stack.pushPose();
            stack.translate(-camera.x, -camera.y, -camera.z);
            BlockHitResult hit = drawGuide(player, partial, stack.last(), buffers.getBuffer(RenderType.lines()));
            buffers.endBatch(RenderType.lines());
            if (hit != null) {
                drawLandingMarker(stack.last(), buffers.getBuffer(LANDING_MARKER), hit);
                buffers.endBatch(LANDING_MARKER);
            }
            stack.popPose();
        }
        buffers.endBatch(DryadFruitCubeRenderer.fruitRenderType());
    }

    private static void renderFruit(Player player, DryadThrowClient.Pose animation, float partial, Vec3 origin,
                                    PoseStack stack, MultiBufferSource buffers, int light, Quaternionf orientation) {
        if (fruitModel == null) {
            fruitModel = Minecraft.getInstance().getEntityModels().bakeLayer(DryadFruitCubeRenderer.LAYER);
        }
        Vec3 offset = DryadThrowClient.heldPoint(player, animation, partial).subtract(origin);
        stack.pushPose();
        stack.translate(offset.x, offset.y, offset.z);
        if (orientation != null) stack.mulPose(orientation);
        DryadFruitCubeRenderer.renderHeld(fruitModel, stack, buffers, light, animation.stretch());
        stack.popPose();
    }

    private static BlockHitResult drawGuide(Player player, float partial, PoseStack.Pose pose, VertexConsumer buffer) {
        DryadFruitFlight.Launch launch = DryadFruitFlight.launch(player, partial);
        Vec3 point = launch.position();
        Vec3 velocity = launch.velocity();
        for (int tick = 0; tick < DryadFruitFlight.MAX_TICKS; tick++) {
            Vec3 next = point.add(velocity);
            if (next.y < player.level().getMinBuildHeight()) break;
            BlockHitResult hit = DryadFruitFlight.trace(player.level(), point, next);
            boolean landed = hit.getType() == HitResult.Type.BLOCK;
            if (landed) {
                Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
                next = hit.getLocation().add(normal.scale(0.02));
            }
            drawSegment(pose, buffer, point, next);
            if (landed) return hit;
            point = next;
            velocity = DryadFruitFlight.nextVelocity(velocity);
        }
        return null;
    }

    private static void drawLandingMarker(PoseStack.Pose pose, VertexConsumer buffer, BlockHitResult hit) {
        Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        Vec3 center = hit.getLocation().add(normal.scale(0.02));
        Vec3 axis = Math.abs(normal.y) > 0.5 ? new Vec3(0.33, 0, 0) : new Vec3(0, 0.33, 0);
        Vec3 cross = normal.cross(axis);
        markerVertex(pose, buffer, center.subtract(axis).subtract(cross), normal, 0, RING_V0);
        markerVertex(pose, buffer, center.add(axis).subtract(cross), normal, 1, RING_V0);
        markerVertex(pose, buffer, center.add(axis).add(cross), normal, 1, RING_V1);
        markerVertex(pose, buffer, center.subtract(axis).add(cross), normal, 0, RING_V1);
    }

    private static void markerVertex(PoseStack.Pose pose, VertexConsumer buffer, Vec3 point, Vec3 normal, float u, float v) {
        buffer.addVertex(pose.pose(), (float) point.x, (float) point.y, (float) point.z)
                .setColor(248, 250, 255, 155).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, (float) normal.x, (float) normal.y, (float) normal.z);
    }

    private static void drawSegment(PoseStack.Pose pose, VertexConsumer buffer, Vec3 start, Vec3 end) {
        Vec3 direction = end.subtract(start).normalize();
        if (direction.lengthSqr() == 0) return;
        buffer.addVertex(pose.pose(), (float) start.x, (float) start.y, (float) start.z)
                .setColor(248, 250, 255, 82).setNormal(pose, (float) direction.x, (float) direction.y, (float) direction.z);
        buffer.addVertex(pose.pose(), (float) end.x, (float) end.y, (float) end.z)
                .setColor(248, 250, 255, 82).setNormal(pose, (float) direction.x, (float) direction.y, (float) direction.z);
    }
}
