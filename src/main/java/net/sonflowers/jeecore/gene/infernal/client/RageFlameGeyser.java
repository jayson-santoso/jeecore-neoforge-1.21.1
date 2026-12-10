package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/** Renders the vanilla fire model with its animated atlas sprites and no lighting multiplier. */
final class RageFlameGeyser {
    static final int LIFETIME = 12;
    static final RenderType LAYER = RenderType.create("infernal_rage_flame_geyser",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(TextureAtlas.LOCATION_BLOCKS, false, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .createCompositeState(false));
    private static final int TICKS_PER_FRAME = 2;
    private static final float HEIGHT_SCALE = 0.64f;
    private static final float GROUND_CLEARANCE = 0.04f;
    private static final int UV_OFFSET = DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.UV0) / Integer.BYTES;
    private static final int POSITION_OFFSET =
            DefaultVertexFormat.BLOCK.getOffset(VertexFormatElement.POSITION) / Integer.BYTES;
    private static final BlockState FIRE = Blocks.FIRE.defaultBlockState()
            .setValue(BlockStateProperties.NORTH, true)
            .setValue(BlockStateProperties.EAST, true)
            .setValue(BlockStateProperties.SOUTH, true)
            .setValue(BlockStateProperties.WEST, true)
            .setValue(BlockStateProperties.UP, false);

    // Start at keyframe 2 of the source animation so fire is visible on the hit.
    private static final Column[] COLUMNS = {
            new Column(1.5f, new Frame[] {
                    new Frame(1.3785f, -0.0508f), new Frame(1.4102f, -0.0494f),
                    new Frame(1.2268f, -0.0422f), new Frame(0.0013f, 0.0056f)
            }),
            new Column(1.0f, new Frame[] {
                    new Frame(1.2079f, 0.0026f), new Frame(2.4221f, 0.0827f),
                    new Frame(2.4375f, 0.0837f), new Frame(2.1214f, 0.0702f),
                    new Frame(0.0027f, -0.0206f)
            }),
            new Column(0.5f, new Frame[] {
                    new Frame(0.0043f, -0.1219f), new Frame(2.1061f, -0.0534f),
                    new Frame(3.9100f, 0.0054f), new Frame(3.9375f, 0.0062f),
                    new Frame(3.4147f, -0.0104f), new Frame(0.0043f, -0.1188f)
            })
    };

    private record Frame(float height, float yOffset) {}
    private record Column(float width, Frame[] frames) {}

    private RageFlameGeyser() {}

    static List<BakedQuad> fireQuads(Minecraft minecraft) {
        return minecraft.getBlockRenderer().getBlockModel(FIRE)
                .getQuads(FIRE, null, RandomSource.create(0), ModelData.EMPTY, null);
    }

    static void render(VertexConsumer vertices, Matrix4f pose, Vec3 feet, float age, List<BakedQuad> quads) {
        render(vertices, pose, feet, age, quads, 1, COLUMNS.length, 255);
    }

    static void renderFootstep(VertexConsumer vertices, Matrix4f pose, Vec3 feet, float age, float scale,
                               List<BakedQuad> quads) {
        int alpha = Math.round(255 * Mth.clamp((LIFETIME - age) / 4, 0, 1));
        render(vertices, pose, feet, age, quads, scale / 6, 2, alpha);
    }

    private static void render(VertexConsumer vertices, Matrix4f pose, Vec3 feet, float age, List<BakedQuad> quads,
                               float scale, int layers, int alpha) {
        for (int layer = 0; layer < layers; layer++) {
            Column column = COLUMNS[layer];
            Frame[] frames = column.frames();
            float progress = Mth.clamp(age / TICKS_PER_FRAME - 1, 0, frames.length - 1);
            int frame = Mth.floor(progress);
            Frame from = frames[frame];
            Frame to = frames[Math.min(frame + 1, frames.length - 1)];
            float blend = progress - frame;
            float height = Mth.lerp(blend, from.height(), to.height()) * HEIGHT_SCALE * scale;
            if (height < 0.01f) continue;
            float width = column.width() * scale;
            float lift = (GROUND_CLEARANCE + Math.max(0, Mth.lerp(blend, from.yOffset(), to.yOffset()))) * scale;
            for (BakedQuad quad : quads) {
                int[] data = quad.getVertices();
                int stride = data.length / 4;
                for (int vertex = 0; vertex < 4; vertex++) {
                    int start = vertex * stride;
                    int position = start + POSITION_OFFSET;
                    int uv = start + UV_OFFSET;
                    float x = (float) feet.x + (Float.intBitsToFloat(data[position]) - 0.5f) * width;
                    float y = (float) feet.y + lift + Float.intBitsToFloat(data[position + 1]) * height;
                    float z = (float) feet.z + (Float.intBitsToFloat(data[position + 2]) - 0.5f) * width;
                    vertices.addVertex(pose, x, y, z)
                            .setUv(Float.intBitsToFloat(data[uv]), Float.intBitsToFloat(data[uv + 1]))
                            .setColor(255, 255, 255, alpha);
                }
            }
        }
    }
}
