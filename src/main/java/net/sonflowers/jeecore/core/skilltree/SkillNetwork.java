package net.sonflowers.jeecore.core.skilltree;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.sonflowers.jeecore.JeeCore;

import java.util.List;

/** The skill tree packets. */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class SkillNetwork {
    private SkillNetwork() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, name));
    }

    /** To the client: the server's skill_tree.json. */
    public record Tree(String json) implements CustomPacketPayload {
        public static final Type<Tree> TYPE = named("skill_tree");
        public static final StreamCodec<ByteBuf, Tree> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(262144), Tree::json, Tree::new);
        @Override public Type<Tree> type() { return TYPE; }
    }

    /** To the client: what this player owns. It is also the answer to every Buy. */
    public record State(boolean active, int balance, List<String> owned) implements CustomPacketPayload {
        public static final Type<State> TYPE = named("skill_state");
        public static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, State::active,
                ByteBufCodecs.VAR_INT, State::balance,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), State::owned, State::new);
        @Override public Type<State> type() { return TYPE; }
    }

    /** To the server: buy this upgrade. An empty id only asks for the current state. */
    public record Buy(String id) implements CustomPacketPayload {
        public static final Type<Buy> TYPE = named("skill_buy");
        public static final StreamCodec<ByteBuf, Buy> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(128), Buy::id, Buy::new);
        @Override public Type<Buy> type() { return TYPE; }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(Tree.TYPE, Tree.CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientSkills.setTree(payload.json())));
        registrar.playToClient(State.TYPE, State.CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientSkills.setState(payload)));
        registrar.playToServer(Buy.TYPE, Buy.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            if (payload.id().isEmpty()) Skills.sync(player);
            else Skills.buy(player, payload.id());
        }));
    }
}
