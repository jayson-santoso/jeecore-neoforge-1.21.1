package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemImpactShake;

/**
 * Clientbound payload. Carries a landing shake attenuated by server-side recipient distance.
 */
public record TerragolemImpactShakePayload(float strength) implements CustomPacketPayload {
    public static final Type<TerragolemImpactShakePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_impact_shake"));
    public static final StreamCodec<ByteBuf, TerragolemImpactShakePayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.FLOAT, TerragolemImpactShakePayload::strength,
                    TerragolemImpactShakePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(TerragolemImpactShakePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().getReceptionSide().isClient()) TerragolemImpactShake.trigger(payload.strength());
        });
    }
}
