package net.sonflowers.jeecore.gene.infernal.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionFireballAnimation;
import net.sonflowers.jeecore.gene.infernal.client.PounceImpactBlastRenderer;

public record IgnitionFireballVfxPayload(int shooterId, Vec3 impact) implements CustomPacketPayload {
    public static final Type<IgnitionFireballVfxPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "ignition_fireball_vfx"));
    public static final StreamCodec<ByteBuf, IgnitionFireballVfxPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public IgnitionFireballVfxPayload decode(ByteBuf buf) {
            int shooter = ByteBufCodecs.VAR_INT.decode(buf);
            return shooter >= 0 ? launch(shooter) : impact(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
        }

        @Override
        public void encode(ByteBuf buf, IgnitionFireballVfxPayload payload) {
            ByteBufCodecs.VAR_INT.encode(buf, payload.shooterId());
            if (payload.impact() != null) {
                buf.writeDouble(payload.impact().x);
                buf.writeDouble(payload.impact().y);
                buf.writeDouble(payload.impact().z);
            }
        }
    };

    public static IgnitionFireballVfxPayload launch(int shooter) {
        return new IgnitionFireballVfxPayload(shooter, null);
    }

    public static IgnitionFireballVfxPayload impact(Vec3 position) {
        return new IgnitionFireballVfxPayload(-1, position);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(IgnitionFireballVfxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (payload.impact() == null) IgnitionFireballAnimation.start(payload.shooterId());
            else PounceImpactBlastRenderer.spawnFireball(payload.impact());
        });
    }
}
