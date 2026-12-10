package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.client.TerraArmorShockwaveRenderer;

public record TerraArmorShockwavePayload(Vec3 origin, Vec3 direction, float range, float width, boolean excavation)
        implements CustomPacketPayload {
    public TerraArmorShockwavePayload(Vec3 origin, Vec3 direction, float range, float width) {
        this(origin, direction, range, width, false);
    }

    public static final Type<TerraArmorShockwavePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terra_armor_shockwave"));

    public static final StreamCodec<ByteBuf, TerraArmorShockwavePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public TerraArmorShockwavePayload decode(ByteBuf buffer) {
            Vec3 origin = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
            Vec3 direction = new Vec3(buffer.readFloat(), buffer.readFloat(), buffer.readFloat()).normalize();
            return new TerraArmorShockwavePayload(origin, direction, buffer.readFloat(), buffer.readFloat(),
                    buffer.readBoolean());
        }

        @Override
        public void encode(ByteBuf buffer, TerraArmorShockwavePayload wave) {
            buffer.writeDouble(wave.origin.x);
            buffer.writeDouble(wave.origin.y);
            buffer.writeDouble(wave.origin.z);
            buffer.writeFloat((float) wave.direction.x);
            buffer.writeFloat((float) wave.direction.y);
            buffer.writeFloat((float) wave.direction.z);
            buffer.writeFloat(wave.range);
            buffer.writeFloat(wave.width);
            buffer.writeBoolean(wave.excavation);
        }
    };

    @Override
    public Type<TerraArmorShockwavePayload> type() {
        return TYPE;
    }

    public static void handle(TerraArmorShockwavePayload wave, IPayloadContext context) {
        context.enqueueWork(() -> TerraArmorShockwaveRenderer.spawn(wave));
    }
}
