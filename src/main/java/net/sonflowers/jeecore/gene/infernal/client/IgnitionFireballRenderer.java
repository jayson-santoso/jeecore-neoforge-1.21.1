package net.sonflowers.jeecore.gene.infernal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.registry.ModEntities;
import net.sonflowers.jeecore.gene.infernal.entity.IgnitionFireballEntity;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class IgnitionFireballRenderer extends EntityRenderer<IgnitionFireballEntity> {
    private static final float SIZE = 0.30f;
    private static final ResourceLocation TAIL = ResourceLocation.fromNamespaceAndPath(
            JeeCore.MOD_ID, "textures/entity/infernal/pounce_fireball.png");
    private final Map<IgnitionFireballEntity, SmokeSample> smokeSamples = new WeakHashMap<>();

    private record SmokeSample(int tick, Vec3 center) {}

    private IgnitionFireballRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.IGNITION_FIREBALL.get(), IgnitionFireballRenderer::new);
    }

    @Override
    public void render(IgnitionFireballEntity ball, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        Vec3 center = new Vec3(0, ball.getBbHeight() * 0.5, 0);
        Vec3 velocity = ball.getDeltaMovement();
        if (velocity.lengthSqr() < 0.001) velocity = ball.position().subtract(ball.getPosition(0));
        float age = ball.tickCount + partialTick;
        if (velocity.lengthSqr() > 0.001) {
            Vec3 direction = velocity.normalize();
            PounceTrailRenderer.drawFlameTail(buffers.getBuffer(PounceTrailRenderer.FLAME_TAIL), pose.last().pose(),
                    center.subtract(direction.scale(0.07)), direction, direction, velocity.length(), SIZE, age, ball.getId());
        }
        PounceFireball.draw(buffers.getBuffer(PounceFireball.LAYER), pose.last().pose(), center, age, ball.getId(), SIZE);
        emitSmoke(ball, ball.position().add(center));
    }

    private void emitSmoke(IgnitionFireballEntity ball, Vec3 center) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused()) return;
        SmokeSample previous = smokeSamples.get(ball);
        if (previous != null && previous.tick() == ball.tickCount) return;
        smokeSamples.put(ball, new SmokeSample(ball.tickCount, center));
        if (previous == null) return;
        Vec3 travel = center.subtract(previous.center());
        double distance = travel.length();
        if (distance > 0.02 && distance < 4) {
            PounceTrailRenderer.spawnWake(minecraft, previous.center(), travel, distance, ball.level().random, 0.40f);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(IgnitionFireballEntity entity) {
        return TAIL;
    }
}
