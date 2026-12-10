package net.sonflowers.jeecore.gene.terragolem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.sonflowers.jeecore.core.registry.ModSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Plays positional primary charge audio and the secondary beam's intro and sustain loop.
 */
@EventBusSubscriber(modid = net.sonflowers.jeecore.JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerragolemBeamSounds {
    private static final Map<UUID, SecondaryBeam> SECONDARY_BEAMS = new HashMap<>();
    private static final Map<UUID, BeamLoop> CHARGE_LOOPS = new HashMap<>();
    private static final Map<UUID, BeamLoop> CHARGE_LAYERS = new HashMap<>();
    private static net.minecraft.client.multiplayer.ClientLevel previousLevel;

    public static void stopChargeLayer(UUID playerId) {
        BeamLoop sound = CHARGE_LAYERS.remove(playerId);
        if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
    }

    public static void setSecondaryBeam(UUID playerId, boolean held, boolean altLoop, boolean playIntro) {
        Minecraft mc = Minecraft.getInstance();
        updateLevel(mc);
        if (!held) {
            stopSecondaryBeam(playerId);
        } else if (mc.level != null && (mc.player == null || !playerId.equals(mc.player.getUUID())
                || TerragolemReadyUpInputHandler.isSecondaryHeld())) {
            SECONDARY_BEAMS.putIfAbsent(playerId, new SecondaryBeam(altLoop, playIntro));
        }
    }

    public static void stopSecondaryBeam(UUID playerId) {
        SecondaryBeam beam = SECONDARY_BEAMS.remove(playerId);
        if (beam != null) beam.fadeOut();
    }

    private static void updateLevel(Minecraft mc) {
        if (previousLevel != mc.level) {
            SECONDARY_BEAMS.values().forEach(beam -> beam.stop(mc.getSoundManager()));
            SECONDARY_BEAMS.clear();
            CHARGE_LOOPS.values().forEach(mc.getSoundManager()::stop);
            CHARGE_LOOPS.clear();
            CHARGE_LAYERS.values().forEach(mc.getSoundManager()::stop);
            CHARGE_LAYERS.clear();
            previousLevel = mc.level;
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        updateLevel(mc);
        if (mc.level == null || mc.isPaused()) return;
        CHARGE_LOOPS.entrySet().removeIf(entry -> {
            Player player = mc.level.getPlayerByUUID(entry.getKey());
            if (player != null && player.isAlive() && TerragolemReadyUpRenderer.isReadyUp(entry.getKey())) return false;
            mc.getSoundManager().stop(entry.getValue());
            stopChargeLayer(entry.getKey());
            return true;
        });
        SECONDARY_BEAMS.entrySet().removeIf(entry -> {
            Player player = mc.level.getPlayerByUUID(entry.getKey());
            SecondaryBeam beam = entry.getValue();
            if (TerragolemReadyUpRenderer.isHeld(entry.getKey())) {
                if (player != null && player.isAlive()) {
                    beam.tick(player, mc.getSoundManager());
                    return false;
                }
                // Tracking packets can arrive just before the player enters the client level.
                if (player == null && !beam.started && ++beam.waitTicks <= 20) return false;
            }
            beam.stop(mc.getSoundManager());
            return true;
        });
        for (Player player : mc.level.players()) {
            if (player.isAlive() && TerragolemReadyUpRenderer.isReadyUp(player.getUUID())
                    && !CHARGE_LOOPS.containsKey(player.getUUID())) {
                BeamLoop hum = new BeamLoop(player, SoundEvents.BEACON_AMBIENT, 0.5f, 0.6f, false, true);
                CHARGE_LOOPS.put(player.getUUID(), hum);
                mc.getSoundManager().play(hum);
                if (player != mc.player || TerragolemReadyUpInputHandler.isPrimaryHeld()) {
                    BeamLoop layer = new BeamLoop(player, ModSounds.TERRAGOLEM_PRIMARY_CHARGE_LAYER.get(),
                            0.47f, 1.0f, false, false);
                    CHARGE_LAYERS.put(player.getUUID(), layer);
                    mc.getSoundManager().play(layer);
                }
            }
        }
    }

    private static final class SecondaryBeam {
        private static final float LOOP_VOLUME = 0.90f;
        private final boolean altLoop;
        private final boolean playIntro;
        private boolean started;
        private int waitTicks;
        private BeamLoop intro;
        private BeamLoop loop;

        SecondaryBeam(boolean altLoop, boolean playIntro) {
            this.altLoop = altLoop;
            this.playIntro = playIntro;
        }

        void tick(Player player, SoundManager sounds) {
            if (started) return;
            started = true;
            if (playIntro) {
                intro = new BeamLoop(player, ModSounds.TERRAGOLEM_SECONDARY_BEAM_START.get(),
                        0.92f, 1.0f, true, false);
                sounds.play(intro);
            }
            SoundEvent sustain = altLoop ? ModSounds.TERRAGOLEM_SECONDARY_BEAM_LOOP_ALT.get()
                    : ModSounds.TERRAGOLEM_SECONDARY_BEAM_LOOP.get();
            loop = new BeamLoop(player, sustain, LOOP_VOLUME, 1.0f, true, true);
            // Both sounds start on the same tick. Raise the loop beneath the intro's tail.
            loop.fadeIn(playIntro ? 4 : 0, playIntro ? 12 : 4);
            sounds.play(loop);
        }

        void fadeOut() {
            if (intro != null) intro.fadeOut(3);
            if (loop != null) loop.fadeOut(8);
        }

        void stop(SoundManager sounds) {
            if (intro != null) sounds.stop(intro);
            if (loop != null) sounds.stop(loop);
        }
    }

    private static final class BeamLoop extends AbstractTickableSoundInstance {
        private final Player player;
        private final boolean secondary;
        private final float targetVolume;
        private int age;
        private int fadeInDelay;
        private int fadeInTicks;
        private int fadeOutTicks;
        private int fadeOutAge;
        private float releaseVolume;
        BeamLoop(Player player, SoundEvent sound, float volume, float pitch, boolean secondary, boolean loop) {
            super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.player = player;
            this.secondary = secondary;
            this.targetVolume = volume;
            this.volume = volume;
            this.pitch = pitch;
            looping = loop;
            delay = 0;
            x = player.getX(); y = player.getY(); z = player.getZ();
        }

        void fadeIn(int delay, int ticks) {
            fadeInDelay = delay;
            fadeInTicks = ticks;
            volume = 0.005f;
        }

        void fadeOut(int ticks) {
            fadeOutTicks = ticks;
            fadeOutAge = 0;
            releaseVolume = volume;
        }

        @Override public void tick() {
            if (Minecraft.getInstance().level != player.level() || !player.isAlive() || player.isRemoved()) {
                stop();
                return;
            }
            x = player.getX(); y = player.getY(); z = player.getZ();
            if (fadeOutTicks > 0) {
                if (++fadeOutAge >= fadeOutTicks) stop();
                else {
                    float remaining = 1.0f - fadeOutAge / (float) fadeOutTicks;
                    volume = releaseVolume * remaining * remaining;
                }
                return;
            }
            if (!(secondary ? TerragolemReadyUpRenderer.isHeld(player.getUUID())
                    : TerragolemReadyUpRenderer.isReadyUp(player.getUUID()))) {
                stop();
                return;
            }
            if (fadeInTicks > 0) {
                float progress = Math.clamp((++age - fadeInDelay) / (float) fadeInTicks, 0.0f, 1.0f);
                volume = Math.max(0.005f, targetVolume * progress * progress * (3.0f - 2.0f * progress));
                if (progress >= 1.0f) fadeInTicks = 0;
            }
        }
    }
}
