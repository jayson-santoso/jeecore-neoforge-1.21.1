package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemCarryClient;

/** Mirrors the server carry relationship for first- and third-person rendering. */
public record TerragolemCarryStatePayload(int holderId, int mobId, int elapsedTicks,
                                         int limitTicks) implements CustomPacketPayload {
    public static final Type<TerragolemCarryStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_carry_state"));
    public static final StreamCodec<ByteBuf, TerragolemCarryStatePayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, TerragolemCarryStatePayload::holderId,
                    ByteBufCodecs.VAR_INT, TerragolemCarryStatePayload::mobId,
                    ByteBufCodecs.VAR_INT, TerragolemCarryStatePayload::elapsedTicks,
                    ByteBufCodecs.VAR_INT, TerragolemCarryStatePayload::limitTicks, TerragolemCarryStatePayload::new);

    @Override
    public Type<TerragolemCarryStatePayload> type() { return TYPE; }

    public static void handle(TerragolemCarryStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> TerragolemCarryClient.setCarry(payload.holderId(), payload.mobId(),
                payload.elapsedTicks(), payload.limitTicks()));
    }
}
