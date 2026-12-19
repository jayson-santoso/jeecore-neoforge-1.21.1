package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.EnumSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class InfernalIgnitionArmLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final int FRAMES = 8;
    private static final int COMBUSTION_START = FRAMES + RageFlameExtinguish.FRAMES;
    private static final int SPARK_START = COMBUSTION_START + IgnitionFlickAnimation.COMBUSTION_FRAMES;
    private static final int ATLAS_ROWS = SPARK_START + IgnitionFlickAnimation.SPARK_FRAMES;
    private static final int SKIN_SIZE = 64;
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/entity/infernal/ignition_arm.png");
    private static final RenderType MASK = createLayer("infernal_ignition_arm", RenderStateShard.TRANSLUCENT_TRANSPARENCY);
    private static final RenderType GLOW = createLayer("infernal_ignition_arm_glow", RenderStateShard.LIGHTNING_TRANSPARENCY);
    private static final ArmTextures CLASSIC_LEFT = createTextures(false, false);
    private static final ArmTextures CLASSIC_RIGHT = createTextures(false, true);
    private static final ArmTextures SLIM_LEFT = createTextures(true, false);
    private static final ArmTextures SLIM_RIGHT = createTextures(true, true);

    private record FlameFrame(ModelPart.Cube mask, ModelPart.Cube glow) {}
    private record ArmTextures(ModelPart.Cube skin, ModelPart.Cube sleeve, FlameFrame[] flames, float centerX) {}

    private InfernalIgnitionArmLayer(PlayerRenderer renderer) {
        super(renderer);
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) renderer.addLayer(new InfernalIgnitionArmLayer(renderer));
        }
    }

    private static RenderType createLayer(String name, RenderStateShard.TransparencyStateShard blend) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 512, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, false, false))
                        .setTransparencyState(blend)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    private static ArmTextures createTextures(boolean slim, boolean right) {
        FlameFrame[] frames = new FlameFrame[ATLAS_ROWS];
        for (int frame = 0; frame < ATLAS_ROWS; frame++) {
            frames[frame] = new FlameFrame(createCube(slim, right, frame, 0.28f),
                    createCube(slim, right, frame, 0.48f));
        }
        int width = slim ? 3 : 4;
        int x = right ? 1 - width : -1;
        ModelPart.Cube skin = skinCube(right ? 40 : 32, right ? 16 : 48, x, width, 0);
        ModelPart.Cube sleeve = skinCube(right ? 40 : 48, right ? 32 : 48, x, width, 0.25f);
        return new ArmTextures(skin, sleeve, frames, x + width / 2.0f);
    }

    private static ModelPart.Cube skinCube(int u, int v, int x, int width, float expansion) {
        return new ModelPart.Cube(u, v, x, -2, -2, width, 12, 4,
                expansion, expansion, expansion, false, SKIN_SIZE, SKIN_SIZE, EnumSet.allOf(Direction.class));
    }

    private static ModelPart.Cube createCube(boolean slim, boolean right, int frame, float expansion) {
        int width = slim ? 3 : 4;
        int x = right ? 1 - width : -1;
        return new ModelPart.Cube(slim ? 16 : 0, frame * SKIN_SIZE, x, -2, -2, width, 12, 4,
                expansion, expansion, expansion, !right, SKIN_SIZE, SKIN_SIZE * ATLAS_ROWS,
                EnumSet.allOf(Direction.class));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (!canShowFlames(player)) return;
        int extinguish = RageFlameExtinguish.frame(player);
        if (RageManager.isRaging(player.getUUID()) || extinguish >= 0) {
            renderArm(pose, buffers, player, getParentModel().leftArm, false, age, extinguish);
            renderArm(pose, buffers, player, getParentModel().rightArm, true, age + 5, extinguish);
        } else if (InfernalChargeVfxRenderer.isIgnitionArmed(player) || showingThrowFlame(player)) {
            boolean right = player.getMainArm() == HumanoidArm.LEFT;
            ModelPart arm = right ? getParentModel().rightArm : getParentModel().leftArm;
            var flick = IgnitionFlickAnimation.active(player);
            if (flick != null && flick.ignited() && InfernalChargeVfxRenderer.isIgnitionArmed(player)) {
                renderFrame(pose, buffers, player, arm, right, COMBUSTION_START + flick.frame(player), age, true);
            } else {
                renderArm(pose, buffers, player, arm, right, age, -1);
            }
        }
    }

    public static void renderFirstPerson(PoseStack pose, MultiBufferSource buffers, AbstractClientPlayer player,
                                         ModelPart arm, boolean right) {
        if (!canShowFlames(player)) return;
        boolean mainArm = right == (player.getMainArm() == HumanoidArm.RIGHT);
        int extinguish = RageFlameExtinguish.frame(player);
        float time = player.tickCount + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        boolean raging = RageManager.isRaging(player.getUUID());
        if (mainArm) {
            if ((raging || extinguish >= 0) && player.getMainHandItem().isEmpty()) {
                renderArm(pose, buffers, player, arm, right, time, extinguish);
            }
            return;
        }
        if (raging) return;
        var flick = IgnitionFlickAnimation.active(player);
        if (flick != null) {
            int row = (flick.ignited() ? COMBUSTION_START : SPARK_START) + flick.frame(player);
            renderFrame(pose, buffers, player, arm, right, row, time, flick.ignited());
            return;
        }
        boolean punching = player instanceof LocalPlayer local && IgnitionFlickAnimation.punchProgress(local) >= 0;
        if (punching || InfernalChargeVfxRenderer.isIgnitionArmed(player)) {
            renderArm(pose, buffers, player, arm, right, time, -1);
        }
    }

    private static boolean canShowFlames(AbstractClientPlayer player) {
        return player.isAlive() && !player.isInvisible() && !player.isSpectator();
    }

    private static boolean showingThrowFlame(AbstractClientPlayer player) {
        float progress = IgnitionFireballAnimation.progress(player);
        return progress >= 0 && progress < 0.35f;
    }

    public static void renderFirstPersonFireArm(PoseStack pose, MultiBufferSource buffers, int light,
                                               AbstractClientPlayer player, boolean right, float partialTick,
                                               boolean flames) {
        ArmTextures textures = textures(player, right);
        var skin = player.getSkin().texture();
        // Center the first-person transform on the knuckles, with the forearm extending back from them.
        pose.pushPose();
        pose.translate(-textures.centerX() / 16, -10 / 16f, 0);
        textures.skin().compile(pose.last(), buffers.getBuffer(RenderType.entitySolid(skin)),
                light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        if (player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            textures.sleeve().compile(pose.last(), buffers.getBuffer(RenderType.entityTranslucent(skin)),
                    light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        }
        if (flames) {
            float time = player.tickCount + partialTick;
            int row = Math.floorMod(Mth.floor(time * 0.60f), FRAMES);
            renderFlame(pose, buffers, textures.flames()[row], time, true);
        }
        pose.popPose();
    }

    private static ArmTextures textures(AbstractClientPlayer player, boolean right) {
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        return right ? (slim ? SLIM_RIGHT : CLASSIC_RIGHT) : (slim ? SLIM_LEFT : CLASSIC_LEFT);
    }

    private static void renderArm(PoseStack pose, MultiBufferSource buffers, AbstractClientPlayer player,
                                  ModelPart arm, boolean right, float time, int extinguish) {
        int row = extinguish >= 0 ? FRAMES + extinguish : Math.floorMod(Mth.floor(time * 0.60f), FRAMES);
        renderFrame(pose, buffers, player, arm, right, row, time, extinguish < 0);
    }

    private static void renderFrame(PoseStack pose, MultiBufferSource buffers, AbstractClientPlayer player,
                                    ModelPart arm, boolean right, int row, float time, boolean glowing) {
        if (!arm.visible) return;
        pose.pushPose();
        arm.translateAndRotate(pose);
        renderFlame(pose, buffers, textures(player, right).flames()[row], time, glowing);
        pose.popPose();
    }

    private static void renderFlame(PoseStack pose, MultiBufferSource buffers, FlameFrame frame,
                                    float time, boolean glowing) {
        frame.mask().compile(pose.last(), buffers.getBuffer(MASK), LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
        if (glowing) {
            float flicker = 0.80f + 0.12f * Mth.sin(time * 2.7f) + 0.08f * Mth.sin(time * 4.6f);
            int glow = Math.round(105 * flicker) << 24 | 0xFFAA46;
            frame.glow().compile(pose.last(), buffers.getBuffer(GLOW), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, glow);
        }
    }
}
