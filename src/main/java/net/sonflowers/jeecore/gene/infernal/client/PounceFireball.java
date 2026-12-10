package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Draws the pounce core as world-space geometry around the moving player. */
final class PounceFireball {
    static final RenderType LAYER = RenderType.create("infernal_pounce_fireball",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

    private record Shell(float halfSize, int rgb, int alpha) {}

    private static final Shell[] SHELLS = {
            new Shell(0.33f, 0xFFF66C, 184),
            new Shell(0.43f, 0xFFAA32, 55),
            new Shell(0.54f, 0xF75622, 32),
            new Shell(0.65f, 0xD91C3B, 18)
    };
    private static final int[][] CORNERS = {
            {-1, -1, -1}, {1, -1, -1}, {1, 1, -1}, {-1, 1, -1},
            {-1, -1, 1}, {1, -1, 1}, {1, 1, 1}, {-1, 1, 1}
    };
    private static final int[][] FACES = {
            {3, 2, 1, 0}, {4, 5, 6, 7}, {0, 4, 7, 3},
            {1, 2, 6, 5}, {3, 7, 6, 2}, {0, 1, 5, 4}
    };
    private static final float[] FACE_LIGHTS = {0.90f, 1, 0.86f, 0.96f, 1, 0.80f};

    private PounceFireball() {}

    static void draw(VertexConsumer vertices, Matrix4f view, Vec3 center, float age, int entityId) {
        draw(vertices, view, center, age, entityId, 1);
    }

    static void draw(VertexConsumer vertices, Matrix4f view, Vec3 center, float age, int entityId, float size) {
        float seed = (entityId & 63) * 0.31f;
        float rotation = age * 0.25f + seed;
        Matrix4f base = new Matrix4f(view).translate((float) center.x, (float) center.y, (float) center.z)
                .rotateY(rotation)
                .rotateX(-0.38f + 0.28f * Mth.sin(age * 0.31f + seed))
                .rotateZ(-0.64f * rotation);
        float growth = Mth.lerp(Mth.clamp(age / 2.5f, 0, 1), 0.55f, 1);
        for (int i = 0; i < SHELLS.length; i++) {
            Shell shell = SHELLS[i];
            // The same irregular pulse reaches each successive shell a little later.
            float phase = (age - i * 1.25f) * 0.88f + seed;
            float wave = Mth.sin(phase + 0.65f * Mth.sin(phase * 0.47f));
            float surge = Math.max(0, wave);
            float scale = shell.halfSize() * growth * size
                    * (0.93f + 0.12f * wave + 0.12f * surge * surge + 0.05f * Mth.sin(phase * 2.07f));
            Matrix4f transform = new Matrix4f(base).rotateZ(i * 0.09f + i * 0.07f * wave)
                    .scale(scale * (1 + 0.10f * Mth.sin(phase)),
                            scale * (1 + 0.10f * Mth.sin(phase - 2.1f)),
                            scale * (1 + 0.10f * Mth.sin(phase + 2.1f)));
            int alpha = i == 0 ? shell.alpha() : Math.round(shell.alpha() * (0.85f + 0.15f * surge));
            drawCube(vertices, transform, shell.rgb(), alpha);
        }
    }

    private static void drawCube(VertexConsumer vertices, Matrix4f transform, int rgb, int alpha) {
        for (int face = 0; face < FACES.length; face++) {
            float light = FACE_LIGHTS[face];
            int red = Math.round((rgb >> 16 & 255) * light);
            int green = Math.round((rgb >> 8 & 255) * light);
            int blue = Math.round((rgb & 255) * light);
            for (int index : FACES[face]) {
                int[] corner = CORNERS[index];
                vertices.addVertex(transform, corner[0], corner[1], corner[2]).setColor(red, green, blue, alpha);
            }
        }
    }
}
