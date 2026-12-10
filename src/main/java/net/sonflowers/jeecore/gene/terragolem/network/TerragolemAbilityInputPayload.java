package net.sonflowers.jeecore.gene.terragolem.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.terragolem.server.TerraArmorManager;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemReadyUpManager;

public record TerragolemAbilityInputPayload(int action) implements CustomPacketPayload {
    public static final int PRIMARY_PRESS = 0;
    public static final int PRIMARY_RELEASE = 1;
    public static final int PRIMARY_CANCEL = 2;
    public static final int SECONDARY_PRESS = 3;
    public static final int SECONDARY_RELEASE = 4;
    public static final int ALTERNATIVE_PRESS = 5;

    public static final Type<TerragolemAbilityInputPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "terragolem_ability_input"));
    public static final StreamCodec<ByteBuf, TerragolemAbilityInputPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, TerragolemAbilityInputPayload::action,
                    TerragolemAbilityInputPayload::new);

    @Override
    public Type<TerragolemAbilityInputPayload> type() { return TYPE; }

    public static void handle(TerragolemAbilityInputPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || !player.isAlive()
                    || player.isSpectator() || GeneHelper.getPlayerGene(player) != Gene.TERRAGOLEM) return;
            switch (payload.action()) {
                case PRIMARY_PRESS -> TerragolemReadyUpManager.activate(player);
                case PRIMARY_RELEASE -> TerragolemReadyUpManager.releasePrimary(player);
                case PRIMARY_CANCEL -> TerragolemReadyUpManager.cancelPrimary(player);
                case SECONDARY_PRESS -> TerragolemReadyUpManager.startHold(player);
                case SECONDARY_RELEASE -> TerragolemReadyUpManager.forceReleaseHold(player);
                case ALTERNATIVE_PRESS -> TerraArmorManager.toggle(player);
                default -> {}
            }
        });
    }
}
