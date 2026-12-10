package net.sonflowers.jeecore.gene.terragolem.network;

import java.util.UUID;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.client.TerraArmorTestLayer;

/**
 * Clientbound payload. Synchronizes TerraArmor's formation and shrink timeline to observers.
 */
public record TerraArmorStatePayload(UUID playerId, long started, boolean forming, float from, long assemblyStarted) implements CustomPacketPayload {
    public static final Type<TerraArmorStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terra-armor"));
    public static final StreamCodec<ByteBuf, TerraArmorStatePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override public TerraArmorStatePayload decode(ByteBuf buffer) {
            return new TerraArmorStatePayload(new UUID(buffer.readLong(), buffer.readLong()), buffer.readLong(), buffer.readBoolean(), buffer.readFloat(), buffer.readLong());
        }
        @Override public void encode(ByteBuf buffer, TerraArmorStatePayload payload) {
            buffer.writeLong(payload.playerId.getMostSignificantBits()); buffer.writeLong(payload.playerId.getLeastSignificantBits());
            buffer.writeLong(payload.started); buffer.writeBoolean(payload.forming); buffer.writeFloat(payload.from);
            buffer.writeLong(payload.assemblyStarted);
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(TerraArmorStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.flow().getReceptionSide().isClient()) TerraArmorTestLayer.receive(payload);
        });
    }
}
