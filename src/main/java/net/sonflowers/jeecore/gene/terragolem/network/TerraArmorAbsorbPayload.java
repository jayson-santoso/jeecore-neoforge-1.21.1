package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.client.TerraArmorMaskOverlay;

/** Triggers first-person visor feedback for a hit absorbed by TerraArmor. */
public record TerraArmorAbsorbPayload() implements CustomPacketPayload {
    public static final Type<TerraArmorAbsorbPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terra_armor_absorb"));
    public static final StreamCodec<ByteBuf, TerraArmorAbsorbPayload> STREAM_CODEC =
            StreamCodec.unit(new TerraArmorAbsorbPayload());

    @Override
    public Type<TerraArmorAbsorbPayload> type() {
        return TYPE;
    }

    public static void handle(TerraArmorAbsorbPayload payload, IPayloadContext context) {
        context.enqueueWork(TerraArmorMaskOverlay::onAbsorbedHit);
    }
}
