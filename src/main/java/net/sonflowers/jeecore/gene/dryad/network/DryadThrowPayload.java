package net.sonflowers.jeecore.gene.dryad.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.client.DryadThrowClient;
import net.sonflowers.jeecore.gene.dryad.server.DryadElixirManager;

public record DryadThrowPayload(int phase, int playerId) implements CustomPacketPayload {
    public static final int IDLE = 0;
    public static final int READY = 1;
    public static final int THROW = 2;
    public static final int RELEASE = 3;
    public static final Type<DryadThrowPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "dryad_throw"));
    public static final StreamCodec<ByteBuf, DryadThrowPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DryadThrowPayload::phase,
            ByteBufCodecs.VAR_INT, DryadThrowPayload::playerId,
            DryadThrowPayload::new);

    @Override
    public Type<DryadThrowPayload> type() {
        return TYPE;
    }

    public static void handle(DryadThrowPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                DryadElixirManager.handleThrowInput(player, payload.phase());
            } else {
                DryadThrowClient.sync(payload);
            }
        });
    }
}
