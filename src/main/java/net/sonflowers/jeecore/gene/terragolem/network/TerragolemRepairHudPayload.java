package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemRepairHud;

public record TerragolemRepairHudPayload(int phase, int durationTicks, int elapsedTicks,
                                        boolean paused) implements CustomPacketPayload {
    public static final int HIDDEN = 0;
    public static final int CHARGING = 1;
    public static final int RELEASE = 2;
    public static final int SUCCESS = 3;
    public static final int MISSED = 4;
    public static final int INTERRUPTED = 5;
    public static final int RESULT_TICKS = 7;

    public static final Type<TerragolemRepairHudPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_repair_hud"));
    public static final StreamCodec<ByteBuf, TerragolemRepairHudPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, TerragolemRepairHudPayload::phase,
                    ByteBufCodecs.VAR_INT, TerragolemRepairHudPayload::durationTicks,
                    ByteBufCodecs.VAR_INT, TerragolemRepairHudPayload::elapsedTicks,
                    ByteBufCodecs.BOOL, TerragolemRepairHudPayload::paused,
                    TerragolemRepairHudPayload::new);

    @Override
    public Type<TerragolemRepairHudPayload> type() { return TYPE; }

    public static void handle(TerragolemRepairHudPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> TerragolemRepairHud.setPhase(payload.phase(), payload.durationTicks(),
                payload.elapsedTicks(), payload.paused()));
    }
}
