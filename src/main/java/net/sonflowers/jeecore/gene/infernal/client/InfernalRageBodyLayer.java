package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class InfernalRageBodyLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final int AFTERIMAGE_TICKS = 13;
    private static final RenderType HIGHLIGHT = RenderType.entityTranslucentEmissive(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/entity/infernal/rage_highlight.png"));

    private record GlowShell(PlayerModel<AbstractClientPlayer> model, int rgb, float opacity,
                             float shake, float speed, int seed) {}

    private record Afterimage(Matrix4f transform, Matrix3f normal, Vec3 camera, Vec3 position, List<PartPose> limbs,
                              float born, int alpha) {}

    private final List<GlowShell> shells;
    private final PlayerModel<AbstractClientPlayer> afterimageModel;
    private final Map<AbstractClientPlayer, ArrayDeque<Afterimage>> afterimages = new WeakHashMap<>();

    private InfernalRageBodyLayer(PlayerRenderer renderer, boolean slim) {
        super(renderer);
        shells = List.of(
                new GlowShell(createShell(slim, 0.28f), 0xFFCAD8, 0.55f, 0.009f, 0.48f, 0x27139),
                new GlowShell(createShell(slim, 0.70f), 0xFF5269, 0.30f, 0.020f, 1.08f, 0x5C783),
                new GlowShell(createShell(slim, 1.15f), 0xFF1426, 0.75f, 0.028f, 0.83f, 0x97451),
                new GlowShell(createShell(slim, 1.70f), 0xD50D2B, 0.25f, 0.042f, 0.63f, 0x13F649)
        );
        afterimageModel = createShell(slim, 0.9f);
    }

    private static PlayerModel<AbstractClientPlayer> createShell(boolean slim, float expansion) {
        ModelPart root = LayerDefinition.create(PlayerModel.createMesh(new CubeDeformation(expansion), slim), 64, 64).bakeRoot();
        return new PlayerModel<>(root, slim);
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new InfernalRageBodyLayer(renderer, skin == PlayerSkin.Model.SLIM));
                renderer.addLayer(new InfernalRageEyeLayer(renderer));
            }
        }
    }

    @SubscribeEvent
    public static void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        if (event.getPlayer() != null) RageManager.endRage(event.getPlayer().getUUID());
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (player.isInvisible() || !player.isAlive() || !RageManager.isRaging(player.getUUID())) {
            afterimages.remove(player);
            return;
        }

        float rage = RageManager.getRagePercent(player.getUUID());
        float time = age + (player.getId() & 31);
        // Warp a steady rhythm so the two beats bunch up and fall apart without abrupt resets.
        float phase = time * 0.095f + 0.14f * Mth.sin(time * 0.16f);
        phase -= Mth.floor(phase);
        float beat = Math.max(pulse(phase, 0.20f, 0.19f), 0.70f * pulse(phase, 0.48f, 0.14f));
        float flicker = 0.84f + 0.10f * Mth.sin(time * 1.8f) + 0.06f * Mth.sin(time * 3.1f);
        int alpha = (int) (255 * (0.08f + beat * 0.38f) * (0.35f + 0.65f * rage) * flicker);
        int playerSeed = player.getUUID().hashCode();
        renderAfterimages(pose, buffers, player, age, alpha);
        for (GlowShell shell : shells) {
            int layerAlpha = (int) (alpha * shell.opacity());
            int color = (layerAlpha << 24) | shell.rgb();
            float amplitude = shell.shake() * (1 + 0.68f * beat);
            float shakeTime = age * shell.speed();
            int seed = playerSeed ^ shell.seed();
            pose.pushPose();
            pose.translate(amplitude * jitter(shakeTime * 0.91f, seed),
                    amplitude * jitter(shakeTime * 1.10f, seed ^ 0x45D9F3B),
                    amplitude * jitter(shakeTime, seed ^ 0x632BE59B));
            renderShell(pose, buffers, shell.model(), color);
            pose.popPose();
        }
    }

    private void renderAfterimages(PoseStack pose, MultiBufferSource buffers, AbstractClientPlayer player, float age, int alpha) {
        Matrix4f transform = pose.last().pose();
        // Inventory and other GUI previews draw the player in a scaled screen-space pose.
        if (transform.getScale(new Vector3f()).lengthSquared() > 12) return;
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 position = player.position();
        ArrayDeque<Afterimage> images = afterimages.computeIfAbsent(player, ignored -> new ArrayDeque<>());
        images.removeIf(image -> age < image.born() || age - image.born() >= AFTERIMAGE_TICKS
                || position.distanceToSqr(image.position()) > 64);

        var vertices = buffers.getBuffer(HIGHLIGHT);
        List<ModelPart> limbs = bodyParts(afterimageModel);
        for (Afterimage image : images) {
            float remaining = 1 - (age - image.born()) / AFTERIMAGE_TICKS;
            int color = ((int) (image.alpha() * remaining * remaining) << 24) | 0xFF2643;
            Vec3 cameraShift = image.camera().subtract(camera);
            PoseStack ghostPose = new PoseStack();
            ghostPose.last().pose().set(image.transform()).translateLocal(
                    (float) cameraShift.x, (float) cameraShift.y, (float) cameraShift.z);
            ghostPose.last().normal().set(image.normal());
            for (int i = 0; i < limbs.size(); i++) {
                ModelPart limb = limbs.get(i);
                limb.loadPose(image.limbs().get(i));
                limb.render(ghostPose, vertices, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
            }
        }

        // Sample intermittently while moving. Each snapshot keeps its pose and world position.
        int tick = Mth.floor(age);
        int cycle = Math.floorDiv(tick, 16);
        int sampleTick = 2 + Math.floorMod(player.getUUID().hashCode() ^ (cycle * 0x9E3779B9), 12);
        Afterimage last = images.peekLast();
        double movement = position.distanceToSqr(player.xo, player.yo, player.zo);
        if (Math.floorMod(tick, 16) == sampleTick && (last == null || Mth.floor(last.born()) != tick)
                && movement >= 0.012 && movement < 16) {
            if (images.size() >= 2) images.removeFirst();
            images.addLast(new Afterimage(new Matrix4f(transform), new Matrix3f(pose.last().normal()), camera, position,
                    bodyParts(getParentModel()).stream().map(ModelPart::storePose).toList(),
                    age, 22 + (int) (alpha * 0.32f)));
        }
    }

    private static float jitter(float time, int seed) {
        int step = Mth.floor(time);
        float fraction = time - step;
        return Mth.lerp(fraction * fraction * (3 - 2 * fraction),
                jitterSample(step, seed), jitterSample(step + 1, seed));
    }

    private static float jitterSample(int step, int seed) {
        int value = seed + step * 0x9E3779B9;
        value = (value ^ (value >>> 16)) * 0x85EBCA6B;
        return ((value ^ (value >>> 13)) & 0xFFFF) / 32767.5f - 1;
    }

    private void renderShell(PoseStack pose, MultiBufferSource buffers, PlayerModel<AbstractClientPlayer> model, int color) {
        getParentModel().copyPropertiesTo(model);
        var vertices = buffers.getBuffer(HIGHLIGHT);
        // Draw the main body parts only so each layer has one surface per limb.
        for (ModelPart part : bodyParts(model)) {
            part.render(pose, vertices, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
        }
    }

    private static List<ModelPart> bodyParts(PlayerModel<AbstractClientPlayer> model) {
        return List.of(model.head, model.body, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg);
    }

    private static float pulse(float phase, float center, float width) {
        float strength = Math.max(0.0f, 1.0f - Math.abs(phase - center) / width);
        return strength * strength;
    }
}
