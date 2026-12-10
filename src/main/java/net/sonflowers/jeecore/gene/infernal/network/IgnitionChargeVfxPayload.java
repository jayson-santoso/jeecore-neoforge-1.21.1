package net.sonflowers.jeecore.gene.infernal.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.infernal.client.InfernalChargeVfxRenderer;
import net.sonflowers.jeecore.gene.infernal.client.PounceImpactBlastRenderer;
import net.sonflowers.jeecore.gene.infernal.client.RageUppercutRenderer;
import net.sonflowers.jeecore.gene.terragolem.client.TerragolemRepairSparkRenderer;

/**
 * Clientbound payload. Triggers client ignition priming or detonation effects.
 */
public record IgnitionChargeVfxPayload(int entityId, Vec3 pos, boolean detonating, boolean timeout,
                                       int flashRecipientId, Vec3 uppercutOrigin, boolean sparksOnly) implements CustomPacketPayload {
    public IgnitionChargeVfxPayload(int entityId, Vec3 pos, boolean detonating, boolean timeout, int flashRecipientId) {
        this(entityId, pos, detonating, timeout, flashRecipientId, null, false);
    }
    public static final CustomPacketPayload.Type<IgnitionChargeVfxPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "ignition_charge_vfx"));

    public static final StreamCodec<ByteBuf, IgnitionChargeVfxPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public IgnitionChargeVfxPayload decode(ByteBuf buf) {
            return new IgnitionChargeVfxPayload(
                    buf.readInt(),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    buf.readInt(),
                    buf.readBoolean() ? new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()) : null,
                    buf.readBoolean()
            );
        }

        @Override
        public void encode(ByteBuf buf, IgnitionChargeVfxPayload payload) {
            buf.writeInt(payload.entityId());
            buf.writeDouble(payload.pos().x);
            buf.writeDouble(payload.pos().y);
            buf.writeDouble(payload.pos().z);
            buf.writeBoolean(payload.detonating());
            buf.writeBoolean(payload.timeout());
            buf.writeInt(payload.flashRecipientId());
            Vec3 uppercut = payload.uppercutOrigin();
            buf.writeBoolean(uppercut != null);
            if (uppercut != null) {
                buf.writeDouble(uppercut.x);
                buf.writeDouble(uppercut.y);
                buf.writeDouble(uppercut.z);
            }
            buf.writeBoolean(payload.sparksOnly());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(IgnitionChargeVfxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (payload.uppercutOrigin() != null) {
                RageUppercutRenderer.spawn(payload.uppercutOrigin());
                PounceImpactBlastRenderer.spawnUppercut(payload.uppercutOrigin());
            }
            if (!payload.detonating()) {
                TerragolemRepairSparkRenderer.spawnIgnitionBurst(payload.pos(), !payload.sparksOnly());
            }
            if (payload.sparksOnly()) return;
            boolean showFlash = context.player().getId() == payload.flashRecipientId();
            if (payload.detonating()) {
                InfernalChargeVfxRenderer.detonate(payload.entityId(), payload.pos(), payload.timeout(), showFlash);
            } else {
                InfernalChargeVfxRenderer.prime(payload.entityId(), payload.pos());
            }
        });
    }
}
