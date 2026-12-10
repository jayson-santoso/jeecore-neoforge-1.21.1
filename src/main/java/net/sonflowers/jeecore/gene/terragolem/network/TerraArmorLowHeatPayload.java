package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemOverheatBarRenderer;

/** Shakes the local heat bar when the server rejects TerraArmor for low heat. */
public record TerraArmorLowHeatPayload() implements CustomPacketPayload {
    public static final Type<TerraArmorLowHeatPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terra_armor_low_heat"));
    public static final StreamCodec<ByteBuf, TerraArmorLowHeatPayload> STREAM_CODEC =
            StreamCodec.unit(new TerraArmorLowHeatPayload());

    @Override
    public Type<TerraArmorLowHeatPayload> type() {
        return TYPE;
    }

    public static void handle(TerraArmorLowHeatPayload payload, IPayloadContext context) {
        context.enqueueWork(TerragolemOverheatBarRenderer::shakeForLowHeat);
    }
}
