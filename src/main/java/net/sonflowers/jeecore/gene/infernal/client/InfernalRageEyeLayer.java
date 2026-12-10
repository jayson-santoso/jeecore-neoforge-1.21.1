package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.joml.Matrix4f;

final class InfernalRageEyeLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final int FRAMES = 6;
    private static final int ATLAS_ROWS = FRAMES + RageFlameExtinguish.FRAMES;
    private static final int LOOP_STEPS = FRAMES * 2 - 2;
    private static final float TEXEL_INSET = 0.5f / 16;
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/entity/infernal/rage_fire_eye.png");
    private static final RenderType FIRE = eyeLayer("infernal_rage_eye", RenderStateShard.TRANSLUCENT_TRANSPARENCY);
    private static final RenderType GLOW = eyeLayer("infernal_rage_eye_glow", RenderStateShard.LIGHTNING_TRANSPARENCY);

    InfernalRageEyeLayer(PlayerRenderer renderer) {
        super(renderer);
    }

    private static RenderType eyeLayer(String name, RenderStateShard.TransparencyStateShard blend) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, false, false))
                        .setTransparencyState(blend)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        if (player.isInvisible() || player.isSpectator() || !player.isAlive()
                || !getParentModel().head.visible) return;
        int extinguish = RageFlameExtinguish.frame(player);
        if (extinguish < 0 && !RageManager.isRaging(player.getUUID())) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getCameraEntity() == player && minecraft.options.getCameraType().isFirstPerson()) return;

        float time = age + (player.getId() & 31);
        pose.pushPose();
        getParentModel().head.translateAndRotate(pose);
        Matrix4f head = pose.last().pose();
        if (extinguish < 0) drawPair(buffers.getBuffer(GLOW), head, time, true, -1);
        drawPair(buffers.getBuffer(FIRE), head, time, false, extinguish);
        pose.popPose();
    }

    private static void drawPair(VertexConsumer vertices, Matrix4f head, float time, boolean glow, int extinguish) {
        for (int eye = 0; eye < 2; eye++) {
            boolean mirrored = eye == 1;
            float phase = mirrored ? time * 0.44f + 3 : time * 0.52f;
            int step = Math.floorMod(Mth.floor(phase), LOOP_STEPS);
            int frame = extinguish >= 0 ? FRAMES + extinguish : Math.min(step, LOOP_STEPS - step);
            float flicker = 0.72f + 0.16f * Mth.sin(phase * 5.4f) + 0.12f * Mth.sin(phase * 8.1f);
            int alpha = extinguish >= 0 ? 255 : Math.round(glow ? 135 * flicker : 223 + 32 * flicker);
            float halfSize = glow ? 3.29f + flicker * 0.44f : 3.01f;
            float centerX = mirrored ? 2.829f : -2.829f;
            float centerY = -5.38f;
            float z = -4.61f / 16;
            float leftU = mirrored ? 1 - TEXEL_INSET : TEXEL_INSET;
            float rightU = 1 - leftU;
            float topV = (frame + TEXEL_INSET) / ATLAS_ROWS;
            float bottomV = (frame + 1 - TEXEL_INSET) / ATLAS_ROWS;
            float left = (centerX - halfSize) / 16;
            float right = (centerX + halfSize) / 16;
            float top = (centerY - halfSize) / 16;
            float bottom = (centerY + halfSize) / 16;
            vertex(vertices, head, left, top, z, leftU, topV, alpha);
            vertex(vertices, head, left, bottom, z, leftU, bottomV, alpha);
            vertex(vertices, head, right, bottom, z, rightU, bottomV, alpha);
            vertex(vertices, head, right, top, z, rightU, topV, alpha);
        }
    }

    private static void vertex(VertexConsumer vertices, Matrix4f head, float x, float y, float z,
                               float u, float v, int alpha) {
        vertices.addVertex(head, x, y, z).setUv(u, v).setColor(255, 255, 255, alpha);
    }
}
