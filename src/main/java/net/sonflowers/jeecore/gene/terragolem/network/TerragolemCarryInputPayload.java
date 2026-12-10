package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemCarryManager;

/** Requests a pickup by entity ID or releases the current mob. */
public record TerragolemCarryInputPayload(int mobId) implements CustomPacketPayload {
    public static final int RELEASE = -1;
    public static final int CANCEL = -2;
    public static final Type<TerragolemCarryInputPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_carry_input"));
    public static final StreamCodec<ByteBuf, TerragolemCarryInputPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, TerragolemCarryInputPayload::mobId,
                    TerragolemCarryInputPayload::new);

    @Override
    public Type<TerragolemCarryInputPayload> type() { return TYPE; }

    public static void handle(TerragolemCarryInputPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (payload.mobId() == RELEASE || payload.mobId() == CANCEL) TerragolemCarryManager.release(player);
            else if (payload.mobId() >= 0) TerragolemCarryManager.tryPickup(player, payload.mobId());
        });
    }
}
