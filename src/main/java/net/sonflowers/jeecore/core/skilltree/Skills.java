package net.sonflowers.jeecore.core.skilltree;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.ability.AbilityHandler;
import net.sonflowers.jeecore.core.gene.GeneDataAttachment;
import net.sonflowers.jeecore.core.gene.GeneHelper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Server side of the skill tree: which upgrades a player owns, buying, and what the upgrades do. Clients only ask;
 * every purchase is checked here.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID)
public final class Skills {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "skill_tree.json");
    private static final String MODIFIER_PREFIX = "skill/";
    /** Owned upgrades of every Origin, so switching Origin and back loses nothing. */
    private static final Supplier<AttachmentType<List<String>>> OWNED = GeneDataAttachment.ATTACHMENT_TYPES.register(
            "skills", () -> AttachmentType.<List<String>>builder(() -> List.of())
                    .serialize(Codec.STRING.listOf()).copyOnDeath().build());

    private static SkillTree tree = SkillTree.EMPTY;
    private static String json = "";

    private Skills() {}

    /** Loads this class before the attachment registry is read. */
    public static void init() {}

    private static boolean active() {
        return tree.enabled && ShardLink.available();
    }

    private static String origin(Player player) {
        return GeneHelper.getPlayerGene(player).getSerializedName();
    }

    // What the abilities ask.

    /** Tells the player why nothing happened, so use it only when the ability is really being used. */
    public static boolean blocksSecondary(Player player) {
        if (!(player instanceof ServerPlayer) || !active()
                || !tree.secondaryLocked(origin(player), player.getData(OWNED))) return false;
        player.displayClientMessage(Component.translatable("message.jeecore.skill_tree.locked",
                Component.keybind("key.jeecore.skill_tree")), true);
        return true;
    }

    /** A cooldown after the player's upgrades. ability is primary, secondary or special. */
    public static int cooldown(Player player, int ticks, String ability) {
        if (ticks <= 0 || !(player instanceof ServerPlayer) || !active()) return ticks;
        return Math.max(1, (int) Math.round(ticks
                * tree.cooldownFactor(origin(player), player.getData(OWNED), ability)));
    }

    // Buying.

    static void buy(ServerPlayer player, String id) {
        SkillTree.Node node = tree.node(id);
        List<String> owned = player.getData(OWNED);
        if (node != null && active() && player.isAlive() && !player.isSpectator() && node.origin().equals(origin(player))
                && !owned.contains(id) && SkillTree.open(node, owned) && ShardLink.take(player, node.price())) {
            List<String> now = new ArrayList<>(owned);
            now.add(id);
            set(player, now);
        } else {
            sync(player);
        }
    }

    private static void set(ServerPlayer player, List<String> owned) {
        player.setData(OWNED, List.copyOf(owned));
        refresh(player);
    }

    /** Applies the upgrades of the player's current Origin and tells the client. */
    public static void refresh(ServerPlayer player) {
        applyAttributes(player);
        AbilityHandler.syncCooldowns(player);
        sync(player);
    }

    static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new SkillNetwork.State(active(), ShardLink.balance(player),
                player.getData(OWNED)));
    }

    private static void applyAttributes(ServerPlayer player) {
        for (Holder<Attribute> attribute : BuiltInRegistries.ATTRIBUTE.holders().toList()) {
            if (!player.getAttributes().hasAttribute(attribute)) continue;
            AttributeInstance instance = player.getAttribute(attribute);
            for (AttributeModifier modifier : List.copyOf(instance.getModifiers())) {
                if (modifier.id().getNamespace().equals(JeeCore.MOD_ID)
                        && modifier.id().getPath().startsWith(MODIFIER_PREFIX)) instance.removeModifier(modifier.id());
            }
        }
        if (active()) {
            List<String> owned = player.getData(OWNED);
            for (SkillTree.Node node : tree.of(origin(player))) {
                if (!node.effect().equals("attribute") || !owned.contains(node.id())) continue;
                BuiltInRegistries.ATTRIBUTE.getHolder(ResourceLocation.parse(node.target())).ifPresent(attribute -> {
                    AttributeInstance instance = player.getAttribute(attribute);
                    // Saved with the player, so extra health is still there after a restart.
                    if (instance != null) instance.addPermanentModifier(new AttributeModifier(
                            ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, MODIFIER_PREFIX + node.id()), node.amount(),
                            AttributeModifier.Operation.valueOf(node.operation().toUpperCase(Locale.ROOT))));
                });
            }
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
    }

    // Loading and sending.

    @SubscribeEvent
    static void onReload(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<String>() {
            @Override
            protected String prepare(ResourceManager resources, ProfilerFiller profiler) {
                try (var reader = resources.getResourceOrThrow(FILE).openAsReader()) {
                    return reader.lines().collect(java.util.stream.Collectors.joining("\n"));
                } catch (IOException e) {
                    LogUtils.getLogger().error("Could not read the skill tree", e);
                    return "";
                }
            }

            @Override
            protected void apply(String text, ResourceManager resources, ProfilerFiller profiler) {
                // A mistake in the file keeps the last good tree.
                try {
                    SkillTree read = SkillTree.parse(text);
                    for (SkillTree.Node node : read.all()) {
                        if (node.effect().equals("attribute")
                                && !BuiltInRegistries.ATTRIBUTE.containsKey(ResourceLocation.parse(node.target())))
                            throw new IllegalArgumentException("skill_tree.json: " + node.id() + " has unknown attribute " + node.target());
                    }
                    tree = read;
                    json = text;
                } catch (RuntimeException e) {
                    LogUtils.getLogger().error("The skill tree file has a mistake", e);
                }
            }
        });
    }

    /** Runs on login and after /reload. */
    @SubscribeEvent
    static void onDatapackSync(OnDatapackSyncEvent event) {
        event.getRelevantPlayers().forEach(player -> {
            if (!json.isEmpty()) PacketDistributor.sendToPlayer(player, new SkillNetwork.Tree(json));
            refresh(player);
        });
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("jeecore").requires(source -> source.hasPermission(2))
                .then(Commands.literal("skills")
                        .then(Commands.literal("reset").then(Commands.argument("target", EntityArgument.player())
                                .executes(context -> {
                                    ServerPlayer player = EntityArgument.getPlayer(context, "target");
                                    set(player, List.of());
                                    context.getSource().sendSuccess(() -> Component.translatable(
                                            "commands.jeecore.skills.reset", player.getDisplayName()), true);
                                    return 1;
                                })))
                        .then(Commands.literal("grant").then(Commands.argument("target", EntityArgument.player())
                                .then(Commands.argument("upgrade", StringArgumentType.greedyString())
                                        .suggests((context, builder) -> {
                                            builder.suggest("all");
                                            tree.all().forEach(node -> builder.suggest(node.id()));
                                            return builder.buildFuture();
                                        })
                                        .executes(context -> {
                                            ServerPlayer player = EntityArgument.getPlayer(context, "target");
                                            String id = StringArgumentType.getString(context, "upgrade");
                                            List<String> owned = new ArrayList<>(player.getData(OWNED));
                                            for (SkillTree.Node node : tree.all()) {
                                                if ((id.equals("all") || id.equals(node.id())) && !owned.contains(node.id()))
                                                    owned.add(node.id());
                                            }
                                            int added = owned.size() - player.getData(OWNED).size();
                                            set(player, owned);
                                            context.getSource().sendSuccess(() -> Component.translatable(
                                                    "commands.jeecore.skills.grant", added, player.getDisplayName()), true);
                                            return added;
                                        }))))));
    }
}
