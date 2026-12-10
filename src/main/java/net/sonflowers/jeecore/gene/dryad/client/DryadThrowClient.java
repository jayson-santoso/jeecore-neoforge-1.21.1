package net.sonflowers.jeecore.gene.dryad.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.ClientHudState;
import net.sonflowers.jeecore.core.client.KeyBindings;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.gene.dryad.DryadFruitFlight;
import net.sonflowers.jeecore.gene.dryad.entity.DryadFruitCubeEntity;
import net.sonflowers.jeecore.gene.dryad.network.DryadThrowPayload;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.Map;

@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class DryadThrowClient {
    private static final int AIM_HOLD_TICKS = 4;
    private static final int READY_REFRESH_TICKS = 20;
    private static final int READY_TIMEOUT_TICKS = 45;
    private static final int THROW_TIMEOUT_TICKS = 30;
    private static final int FOLLOW_THROUGH_TICKS = 6;
    private static final Map<Integer, Animation> ANIMATIONS = new HashMap<>();
    private static ClientLevel level;
    private static LocalPlayer localPlayer;
    private static DryadFruitFlight.Launch localLaunch;
    private static Quaternionf localReleaseOrientation;

    private DryadThrowClient() {}

    @SubscribeEvent
    public static void updateInput(ClientTickEvent.Post event) {
        // LocalPlayer has already sent its normal movement and view update for this tick.
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (level != minecraft.level || localPlayer != player) {
            ANIMATIONS.clear();
            localLaunch = null;
            localReleaseOrientation = null;
            level = minecraft.level;
            localPlayer = player;
        }
        if (player == null) return;

        boolean dryad = GeneHelper.getPlayerGene(player) == Gene.DRYAD;
        long now = player.level().getGameTime();
        ANIMATIONS.values().removeIf(animation -> now - animation.updated() >= lifetime(animation.phase()));
        Animation animation = ANIMATIONS.get(player.getId());
        boolean ready = animation != null && animation.phase() == DryadThrowPayload.READY;
        boolean allowed = dryad && player.isAlive() && !player.isSpectator() && !player.isScoping()
                && !player.isOnFire() && minecraft.screen == null && minecraft.isWindowActive()
                && ClientHudState.getPrimaryCooldown().ready(now);
        if (!allowed && ready) {
            ANIMATIONS.remove(player.getId());
            send(player, DryadThrowPayload.IDLE);
        }
        if (!dryad) return;

        boolean pressed = false;
        while (KeyBindings.PRIMARY_ABILITY.consumeClick()) pressed = true;
        if (!allowed) return;
        boolean down = KeyBindings.PRIMARY_ABILITY.isDown();
        if (ready && !down) {
            startThrow(player, animation, now);
        } else if (ready && now - animation.updated() >= READY_REFRESH_TICKS) {
            ANIMATIONS.put(player.getId(), new Animation(DryadThrowPayload.READY, animation.started(), now, 0, null));
            send(player, DryadThrowPayload.READY);
        } else if (animation == null && pressed) {
            if (down) {
                ANIMATIONS.put(player.getId(), new Animation(DryadThrowPayload.READY, now, now, 0, null));
                send(player, DryadThrowPayload.READY);
            } else {
                startThrow(player, null, now);
            }
        }
    }

    private static void startThrow(LocalPlayer player, Animation ready, long now) {
        localLaunch = DryadFruitFlight.launch(player, 1);
        localReleaseOrientation = null;
        float startReach = ready == null ? 0 : readyReach(now - ready.started());
        ANIMATIONS.put(player.getId(), new Animation(DryadThrowPayload.THROW, now, now, startReach, null));
        send(player, DryadThrowPayload.THROW);
    }

    private static void send(Player player, int phase) {
        PacketDistributor.sendToServer(new DryadThrowPayload(phase, player.getId()));
    }

    public static void sync(DryadThrowPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (level == null || level != minecraft.level || !(level.getEntity(payload.playerId()) instanceof Player player)) return;
        int id = player.getId();
        int phase = payload.phase();
        if (phase == DryadThrowPayload.IDLE) {
            ANIMATIONS.remove(id);
            return;
        }
        Animation previous = ANIMATIONS.get(id);
        long now = level.getGameTime();
        if (previous != null && previous.phase() == phase) {
            ANIMATIONS.put(id, new Animation(phase, previous.started(), now, previous.startReach(), previous.anchor()));
            return;
        }
        if (player == localPlayer && phase == DryadThrowPayload.READY) return;
        if (phase == DryadThrowPayload.RELEASE) {
            Pose held = pose(player, 0);
            Vec3 anchor = held != null && held.hasFruit() ? heldPoint(player, held, 0) : null;
            float stretch = held == null ? DryadFruitFlight.RELEASE_STRETCH : held.stretch();
            if (player == localPlayer && anchor != null && minecraft.options.getCameraType().isFirstPerson()
                    && minecraft.getCameraEntity() == player) {
                localReleaseOrientation = new Quaternionf(minecraft.gameRenderer.getMainCamera().rotation());
            }
            ANIMATIONS.put(id, new Animation(phase, now, now, stretch, anchor));
        } else if (phase == DryadThrowPayload.THROW || phase == DryadThrowPayload.READY) {
            float startReach = previous != null && previous.phase() == DryadThrowPayload.READY
                    ? readyReach(now - previous.started()) : 0;
            ANIMATIONS.put(id, new Animation(phase, now, now, startReach, null));
        }
    }

    public static boolean isAiming(Player player) {
        Animation animation = ANIMATIONS.get(player.getId());
        return player == localPlayer && animation != null && animation.phase() == DryadThrowPayload.READY
                && player.level().getGameTime() - animation.started() >= AIM_HOLD_TICKS;
    }

    public static Pose pose(Player player, float partial) {
        if (player.level() != level || player.isInvisible() || !player.isAlive() || player.isSpectator()) return null;
        Animation animation = ANIMATIONS.get(player.getId());
        if (animation == null) return null;
        float age = player.level().getGameTime() - animation.started() + partial;
        if (animation.phase() == DryadThrowPayload.READY) {
            return new Pose(smooth(age / 2), readyReach(age), 0, 1 - 0.24f * smooth(age / 3), true);
        }
        if (animation.phase() == DryadThrowPayload.THROW) {
            float progress = Mth.clamp(age / DryadFruitFlight.WINDUP_TICKS, 0, 1);
            float reach = Mth.lerp(smooth(progress), animation.startReach(), 1);
            float preload = Mth.lerp(animation.startReach() / 0.28f, 0.94f, 0.76f);
            float stretch = progress < 0.3f ? Mth.lerp(progress / 0.3f, preload, 0.68f)
                    : Mth.lerp(smooth((progress - 0.3f) / 0.7f), 0.68f, DryadFruitFlight.RELEASE_STRETCH);
            float lift = animation.startReach() > 0 ? 1 : smooth(age / 1.2f);
            return new Pose(lift, reach, 0, stretch, true);
        }
        float follow = smooth(age / FOLLOW_THROUGH_TICKS);
        return new Pose(1 - follow, 1, follow, 1, false);
    }

    public static Vec3 heldPoint(Player player, Pose pose, float partial) {
        Vec3 held = DryadFruitFlight.handPoint(player, partial, pose.reach());
        return held.add(flightStart(player, partial).subtract(DryadFruitFlight.handPoint(player, partial, 1))
                .scale(smooth((pose.reach() - 0.28f) / 0.72f)))
                .add(0, -0.26 * (1 - pose.lift()), 0);
    }

    public static Vec3 flightOffset(DryadFruitCubeEntity fruit, float partial) {
        Animation animation = ANIMATIONS.get(fruit.throwerId());
        if (level != fruit.level() || fruit.hasLanded() || fruit.hasBounced() || animation == null || animation.anchor() == null) {
            return Vec3.ZERO;
        }
        float age = level.getGameTime() - animation.started() + partial;
        return animation.anchor().subtract(fruit.getPosition(partial)).scale(1 - smooth(age / 2.5f));
    }

    public static float flightStretch(DryadFruitCubeEntity fruit, float partial) {
        Animation animation = ANIMATIONS.get(fruit.throwerId());
        if (level == fruit.level() && animation != null && animation.anchor() != null) {
            float age = level.getGameTime() - animation.started() + partial;
            return Mth.lerp(smooth(age / 3), animation.startReach(), 1);
        }
        return Mth.lerp(smooth(fruit.flightAge(partial) / 3), DryadFruitFlight.RELEASE_STRETCH, 1);
    }

    static Quaternionf flightOrientation(DryadFruitCubeEntity fruit, float partial, Quaternionf tumble) {
        if (level != fruit.level() || localPlayer == null || fruit.throwerId() != localPlayer.getId()
                || localReleaseOrientation == null) return tumble;
        Animation animation = ANIMATIONS.get(fruit.throwerId());
        if (animation == null || animation.phase() != DryadThrowPayload.RELEASE) return tumble;
        float age = level.getGameTime() - animation.started() + partial;
        return age < 2.5f ? new Quaternionf(localReleaseOrientation).slerp(tumble, smooth(age / 2.5f)) : tumble;
    }

    private static Vec3 flightStart(Player player, float partial) {
        Animation animation = ANIMATIONS.get(player.getId());
        if (player == localPlayer && localLaunch != null && animation != null
                && animation.phase() == DryadThrowPayload.THROW) {
            return localLaunch.position();
        }
        return DryadFruitFlight.launch(player, partial).position();
    }

    private static float readyReach(float age) {
        return 0.28f * smooth(age / 2);
    }

    private static int lifetime(int phase) {
        return switch (phase) {
            case DryadThrowPayload.READY -> READY_TIMEOUT_TICKS;
            case DryadThrowPayload.THROW -> THROW_TIMEOUT_TICKS;
            default -> FOLLOW_THROUGH_TICKS;
        };
    }

    private static float smooth(float value) {
        float t = Mth.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public record Pose(float lift, float reach, float follow, float stretch, boolean hasFruit) {}

    private record Animation(int phase, long started, long updated, float startReach, Vec3 anchor) {}
}
