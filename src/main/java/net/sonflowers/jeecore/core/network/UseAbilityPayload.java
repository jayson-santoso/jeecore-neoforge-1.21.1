package net.sonflowers.jeecore.core.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.ability.AbilityHandler;
import net.sonflowers.jeecore.gene.infernal.server.InfernalChargeManager;

/**
 * Serverbound payload. Requests the sending player's ability through server
 * ability checks.
 */
public record UseAbilityPayload(int slot) implements CustomPacketPayload {
    public static final int PRIMARY = 0;
    public static final int SECONDARY = 1;
    public static final int ALTERNATIVE = 2;
    public static final int IGNITION_FIREBALL = 3;
    public static final CustomPacketPayload.Type<UseAbilityPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "use_ability"));

    public static final StreamCodec<ByteBuf, UseAbilityPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT,
                    UseAbilityPayload::slot,
                    UseAbilityPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(UseAbilityPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                switch (payload.slot()) {
                    case PRIMARY -> AbilityHandler.usePrimaryAbility(player);
                    case SECONDARY -> AbilityHandler.useSecondaryAbility(player);
                    case ALTERNATIVE -> AbilityHandler.useAlternativeAbility(player);
                    case IGNITION_FIREBALL -> InfernalChargeManager.throwFireball(player);
                }
            }
        });
    }
}
