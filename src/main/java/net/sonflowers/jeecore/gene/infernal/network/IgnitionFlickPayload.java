package net.sonflowers.jeecore.gene.infernal.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionEmberTrail;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionFlickAnimation;

/** Plays the owner's flick animation and shares failed flick sparks with observers. */
public record IgnitionFlickPayload(int playerId, boolean ignited) implements CustomPacketPayload {
    public static final Type<IgnitionFlickPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "ignition_flick"));
    public static final StreamCodec<ByteBuf, IgnitionFlickPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, IgnitionFlickPayload::playerId,
                    ByteBufCodecs.BOOL, IgnitionFlickPayload::ignited, IgnitionFlickPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(IgnitionFlickPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!payload.ignited()) IgnitionEmberTrail.spawnFlickSparks(payload.playerId());
            if (context.player().getId() == payload.playerId()) IgnitionFlickAnimation.start(payload.ignited());
        });
    }
}
