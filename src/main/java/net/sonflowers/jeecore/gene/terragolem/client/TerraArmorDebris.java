package net.sonflowers.jeecore.gene.terragolem.client;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.TerraArmorAnimation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Drops detached cosmetic shell snapshots in world space, independently of the moving player.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerraArmorDebris {
    public record Piece(TerraArmorMesh part, Matrix4f transform, int color) {}
    private record Drop(List<Piece> pieces, Vec3 center, float side, float halfHeight, double floor, long started, int light) {}
    private static final List<Drop> DROPS = new ArrayList<>();
    private static ClientLevel level;

    private TerraArmorDebris() {}

    public static Matrix4f worldTransform(PoseStack pose) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return new Matrix4f().translation((float) camera.x, (float) camera.y, (float) camera.z).mul(pose.last().pose());
    }

    public static void capture(List<Piece> pieces, Matrix4f origin, float side, float halfHeight, long started, int light) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || pieces.isEmpty()) return;
        if (level != minecraft.level) { DROPS.clear(); level = minecraft.level; }
        Vector3f point = origin.transformPosition(new Vector3f());
        Vec3 center = new Vec3(point.x, point.y, point.z);
        var hit = level.clip(new ClipContext(center, center.add(0, -5, 0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, minecraft.player));
        double floor = hit.getType() == HitResult.Type.BLOCK ? Math.min(0, hit.getLocation().y + halfHeight - center.y) : -5;
        if (DROPS.size() >= 36) DROPS.removeFirst();
        DROPS.add(new Drop(List.copyOf(pieces), center, side, halfHeight, floor, started, light));
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var minecraft = Minecraft.getInstance();
        if (minecraft.level != level) { DROPS.clear(); level = minecraft.level; }
        if (level == null || DROPS.isEmpty()) return;
        double now = level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(true);
        DROPS.removeIf(drop -> now - drop.started >= TerraArmorAnimation.DROP_TICKS);
        var buffers = minecraft.renderBuffers().bufferSource();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        for (Drop drop : DROPS) {
            float age = (float) Math.max(0, now - drop.started);
            float contact = (float) ((.025 + Math.sqrt(.000625 - .08 * drop.floor)) / .04);
            float flight = Math.min(age, contact);
            double y = Math.max(drop.floor, .025 * age - .02 * age * age);
            float fade = 1 - Mth.clamp((age - 7) / 7, 0, 1);
            for (Piece piece : drop.pieces) {
                pose.pushPose();
                pose.translate(-camera.x, -camera.y, -camera.z);
                pose.translate(drop.center.x + drop.side * .018 * flight, drop.center.y + y, drop.center.z + .01 * flight);
                pose.mulPose(Axis.ZP.rotation(drop.side * flight * .035f));
                pose.translate(-drop.center.x, -drop.center.y, -drop.center.z);
                pose.mulPose(piece.transform);
                int alpha = (int) ((piece.color >>> 24) * fade);
                piece.part.render(pose, buffers, drop.light, alpha << 24 | piece.color & 0xffffff);
                pose.popPose();
            }
        }
        for (Drop drop : DROPS) for (Piece piece : drop.pieces) piece.part.endBatch(buffers);
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == level) { DROPS.clear(); level = null; }
    }
}
