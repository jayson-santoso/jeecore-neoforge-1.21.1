package net.sonflowers.jeecore.gene.dryad.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.client.DryadSnareCastRendering;

/** Notifies the caster when the server accepts a root snare activation. */
public record DryadSnareCastPayload() implements CustomPacketPayload {
    public static final DryadSnareCastPayload INSTANCE = new DryadSnareCastPayload();
    public static final Type<DryadSnareCastPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "dryad_snare_cast"));
    public static final StreamCodec<ByteBuf, DryadSnareCastPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<DryadSnareCastPayload> type() {
        return TYPE;
    }

    public static void handle(DryadSnareCastPayload payload, IPayloadContext context) {
        context.enqueueWork(DryadSnareCastRendering::start);
    }
}
