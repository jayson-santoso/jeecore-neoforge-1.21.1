package net.sonflowers.jeecore.core.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.sonflowers.jeecore.JeeCore;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, JeeCore.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_IGNITE =
            register("terragolem.primary_ignite");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_CHARGE =
            register("terragolem.primary_charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_CHARGE_LAYER =
            register("terragolem.primary_charge_layer");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_CRITICAL =
            register("terragolem.primary_critical");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_TIMEOUT =
            register("terragolem.primary_timeout");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_BLAST =
            register("terragolem.primary_blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_HEAVY_BLAST =
            register("terragolem.primary_heavy_blast");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_PRIMARY_BLAST_ECHO =
            register("terragolem.primary_blast_echo");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_SECONDARY_BEAM_START =
            register("terragolem.secondary_beam_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_SECONDARY_BEAM_LOOP =
            register("terragolem.secondary_beam_loop_1");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_SECONDARY_BEAM_LOOP_ALT =
            register("terragolem.secondary_beam_loop_2");
    public static final DeferredHolder<SoundEvent, SoundEvent> TERRAGOLEM_SECONDARY_BEAM_RELEASE =
            register("terragolem.secondary_beam_release");

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name,
                () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, name)));
    }

    private ModSounds() {}
}
