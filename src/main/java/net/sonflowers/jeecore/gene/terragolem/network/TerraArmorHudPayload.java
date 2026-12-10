package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.ClientHudState;

/** Synchronizes TerraArmor's absorption and grace HUD to its wearer. */
public record TerraArmorHudPayload(int phase, int graceTicks, float absorption, float convertedHeat)
        implements CustomPacketPayload {
    public static final int INACTIVE = 0;
    public static final int ACTIVE = 1;
    public static final int GRACE = 2;

    public static final Type<TerraArmorHudPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terra-armor-hud"));
    public static final StreamCodec<ByteBuf, TerraArmorHudPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TerraArmorHudPayload::phase,
            ByteBufCodecs.VAR_INT, TerraArmorHudPayload::graceTicks,
            ByteBufCodecs.FLOAT, TerraArmorHudPayload::absorption,
            ByteBufCodecs.FLOAT, TerraArmorHudPayload::convertedHeat,
            TerraArmorHudPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    public static void handle(TerraArmorHudPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            double now = ClientHudState.snapshotGameTime(mc);
            ClientHudState.setTerraArmor(payload.phase(), payload.graceTicks(), now);
            double receivedAt = mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(true);
            ClientHudState.setTerraArmorAbsorption(payload.absorption(), payload.convertedHeat(), receivedAt);
        });
    }
}
