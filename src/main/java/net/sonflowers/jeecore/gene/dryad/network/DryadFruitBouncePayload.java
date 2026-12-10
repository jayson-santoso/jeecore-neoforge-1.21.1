package net.sonflowers.jeecore.gene.dryad.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.client.DryadFruitBounceRenderer;

/** Spawns a stationary splat at each bounce, independently of the fruit's later position. */
public record DryadFruitBouncePayload(Vec3 contact, Direction face) implements CustomPacketPayload {
    public static final Type<DryadFruitBouncePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "dryad_fruit_bounce"));

    public static final StreamCodec<ByteBuf, DryadFruitBouncePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public DryadFruitBouncePayload decode(ByteBuf buffer) {
            Vec3 contact = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
            return new DryadFruitBouncePayload(contact, Direction.from3DDataValue(buffer.readUnsignedByte()));
        }

        @Override
        public void encode(ByteBuf buffer, DryadFruitBouncePayload payload) {
            buffer.writeDouble(payload.contact.x);
            buffer.writeDouble(payload.contact.y);
            buffer.writeDouble(payload.contact.z);
            buffer.writeByte(payload.face.get3DDataValue());
        }
    };

    @Override
    public Type<DryadFruitBouncePayload> type() {
        return TYPE;
    }

    public static void handle(DryadFruitBouncePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> DryadFruitBounceRenderer.spawn(payload.contact(), payload.face()));
    }
}
