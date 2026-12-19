package net.sonflowers.jeecore.gene.nimbus.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.nimbus.client.NimbusLandingRenderer;
import java.util.UUID;

/** One server-selected landing animation, shared with the caster and nearby observers. */
public record NimbusLandingPayload(UUID playerId, Vec3 position, int variant, float yaw, float size, float spin)
        implements CustomPacketPayload {
    public static final Type<NimbusLandingPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "nimbus_landing"));
    public static final StreamCodec<ByteBuf, NimbusLandingPayload> STREAM_CODEC = new StreamCodec<>() {
        public NimbusLandingPayload decode(ByteBuf b) {
            return new NimbusLandingPayload(new UUID(b.readLong(), b.readLong()),
                    new Vec3(b.readDouble(), b.readDouble(), b.readDouble()), b.readInt(),
                    b.readFloat(), b.readFloat(), b.readFloat());
        }
        public void encode(ByteBuf b, NimbusLandingPayload p) {
            b.writeLong(p.playerId.getMostSignificantBits()); b.writeLong(p.playerId.getLeastSignificantBits());
            b.writeDouble(p.position.x); b.writeDouble(p.position.y); b.writeDouble(p.position.z);
            b.writeInt(p.variant); b.writeFloat(p.yaw); b.writeFloat(p.size); b.writeFloat(p.spin);
        }
    };
    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    public static void handle(NimbusLandingPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> NimbusLandingRenderer.receive(payload));
    }
}
