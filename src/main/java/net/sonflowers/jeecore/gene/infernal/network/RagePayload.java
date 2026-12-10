package net.sonflowers.jeecore.gene.infernal.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.BeamRenderer;
import net.sonflowers.jeecore.gene.infernal.client.IgnitionEmberTrail;
import net.sonflowers.jeecore.gene.infernal.client.RageFirewallRenderer;
import net.sonflowers.jeecore.gene.nimbus.client.WindRenderer;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;

import java.util.UUID;

/**
 * Clientbound payload. Starts client rage timing for a player.
 */
public record RagePayload(UUID playerUUID, int duration, boolean activation) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<RagePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "rage"));

    public static final StreamCodec<ByteBuf, RagePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public RagePayload decode(ByteBuf buf) {
            long msb = buf.readLong();
            long lsb = buf.readLong();
            int duration = buf.readInt();
            return new RagePayload(new UUID(msb, lsb), duration, buf.readBoolean());
        }

        @Override
        public void encode(ByteBuf buf, RagePayload payload) {
            buf.writeLong(payload.playerUUID().getMostSignificantBits());
            buf.writeLong(payload.playerUUID().getLeastSignificantBits());
            buf.writeInt(payload.duration());
            buf.writeBoolean(payload.activation());
        }
    };

    @Override
    public CustomPacketPayload.Type<RagePayload> type() {
        return TYPE;
    }

    public static void handle(RagePayload payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            RageManager.startRage(payload.playerUUID(), payload.duration());
            if (!payload.activation()) return;
            RageFirewallRenderer.spawn(payload.playerUUID());
            IgnitionEmberTrail.spawnRageBurst(payload.playerUUID());
            if (payload.playerUUID().equals(ctx.player().getUUID())) {
                BeamRenderer.rageFlashIntensity = 1.0f;
                WindRenderer.screenShakeIntensity = Math.max(WindRenderer.screenShakeIntensity, 0.8f);
            }
        });
    }
}
