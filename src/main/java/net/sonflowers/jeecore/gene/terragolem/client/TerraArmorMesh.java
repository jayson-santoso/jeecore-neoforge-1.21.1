package net.sonflowers.jeecore.gene.terragolem.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Draws imported cuboids with authored per-face UVs, including continuous UVs on animated sections.
 */
public final class TerraArmorMesh {
    private record Vertex(float x, float y, float z, float u, float v) {}
    private record Quad(Vertex[] vertices, float nx, float ny, float nz) {}
    private final Map<ResourceLocation, List<Quad>> quads = new LinkedHashMap<>();

    public void append(TerraArmorMesh mesh) {
        mesh.quads.forEach((texture, faces) -> quads.computeIfAbsent(texture, key -> new ArrayList<>()).addAll(faces));
    }

    public static TerraArmorMesh box(float[] sourceMin, float[] sourceMax, float[] min, float[] max,
                                        float[] center, JsonObject faces, float textureWidth, float textureHeight) {
        TerraArmorMesh mesh = new TerraArmorMesh();
        float x0 = min[0], y0 = min[1], z0 = min[2], x1 = max[0], y1 = max[1], z1 = max[2];
        String[] names = {"north", "south", "west", "east", "up", "down"};
        float[][] normals = {{0,0,-1},{0,0,1},{-1,0,0},{1,0,0},{0,-1,0},{0,1,0}};
        float[][][] vertices = {
                {{x1,y0,z0},{x0,y0,z0},{x0,y1,z0},{x1,y1,z0}},
                {{x0,y0,z1},{x1,y0,z1},{x1,y1,z1},{x0,y1,z1}},
                {{x0,y0,z0},{x0,y0,z1},{x0,y1,z1},{x0,y1,z0}},
                {{x1,y0,z1},{x1,y0,z0},{x1,y1,z0},{x1,y1,z1}},
                {{x0,y0,z0},{x1,y0,z0},{x1,y0,z1},{x0,y0,z1}},
                {{x1,y1,z0},{x0,y1,z0},{x0,y1,z1},{x1,y1,z1}}};
        for (int faceIndex = 0; faceIndex < names.length; faceIndex++) {
            if (!faces.has(names[faceIndex])) continue;
            JsonObject face = faces.getAsJsonObject(names[faceIndex]);
            if (!face.has("texture") || face.get("texture").isJsonNull()) continue;
            float width = face.has("texture_width") ? face.get("texture_width").getAsFloat() : textureWidth;
            float height = face.has("texture_height") ? face.get("texture_height").getAsFloat() : textureHeight;
            ResourceLocation texture = ResourceLocation.parse(face.has("material") ? face.get("material").getAsString()
                    : "jeecore:textures/entity/terragolem/terra-armor.png");
            var uv = face.getAsJsonArray("uv");
            Vertex[] mapped = new Vertex[4];
            for (int i = 0; i < 4; i++) {
                float[] p = vertices[faceIndex][i];
                float px = (p[0]-sourceMin[0])/(sourceMax[0]-sourceMin[0]);
                float py = (p[1]-sourceMin[1])/(sourceMax[1]-sourceMin[1]);
                float pz = (p[2]-sourceMin[2])/(sourceMax[2]-sourceMin[2]);
                float u = switch (faceIndex) { case 0, 4, 5 -> px; case 1 -> 1-px; case 2 -> 1-pz; default -> pz; };
                float v = faceIndex < 4 ? py : faceIndex == 4 ? pz : 1-pz;
                int rotation = face.has("rotation") ? Math.floorMod(face.get("rotation").getAsInt(), 360) / 90 : 0;
                for (int turn = 0; turn < rotation; turn++) { float old = u; u = v; v = 1-old; }
                u = (uv.get(0).getAsFloat() + u*(uv.get(2).getAsFloat()-uv.get(0).getAsFloat()))/width;
                v = (uv.get(1).getAsFloat() + v*(uv.get(3).getAsFloat()-uv.get(1).getAsFloat()))/height;
                mapped[i] = new Vertex((p[0]-center[0])/16, (p[1]-center[1])/16, (p[2]-center[2])/16, u, v);
            }
            mesh.quads.computeIfAbsent(texture, key -> new ArrayList<>())
                    .add(new Quad(mapped, normals[faceIndex][0], normals[faceIndex][1], normals[faceIndex][2]));
        }
        return mesh;
    }

    public void render(PoseStack pose, MultiBufferSource buffers, int light, int color) {
        for (var entry : quads.entrySet()) {
            var buffer = buffers.getBuffer(RenderType.entityTranslucent(entry.getKey()));
            for (Quad quad : entry.getValue()) for (Vertex vertex : quad.vertices) {
                buffer.addVertex(pose.last(), vertex.x, vertex.y, vertex.z).setColor(color).setUv(vertex.u, vertex.v)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose.last(), quad.nx, quad.ny, quad.nz);
            }
        }
    }

    public void endBatch(MultiBufferSource.BufferSource buffers) {
        for (ResourceLocation texture : quads.keySet()) buffers.endBatch(RenderType.entityTranslucent(texture));
    }
}
