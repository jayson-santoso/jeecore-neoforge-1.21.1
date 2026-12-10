package net.sonflowers.jeecore.core.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.dryad.entity.DryadFruitCubeEntity;
import net.sonflowers.jeecore.gene.dryad.entity.DryadSporeEntity;
import net.sonflowers.jeecore.gene.infernal.entity.IgnitionFireballEntity;

/**
 * Declares deferred entity registrations for gene gameplay and display effects.
 */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, JeeCore.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<DryadFruitCubeEntity>> DRYAD_FRUIT_CUBE =
            ENTITIES.register("dryad_fruit_cube", () -> EntityType.Builder
                    .<DryadFruitCubeEntity>of(DryadFruitCubeEntity::new, MobCategory.MISC)
                    .sized(DryadFruitCubeEntity.SIZE, 0.5f).noSave().fireImmune()
                    .clientTrackingRange(8).updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .build(JeeCore.MOD_ID + ":dryad_fruit_cube"));
    public static final DeferredHolder<EntityType<?>, EntityType<DryadSporeEntity>> DRYAD_SPORE =
            ENTITIES.register("dryad_spore", () -> EntityType.Builder
                    .<DryadSporeEntity>of(DryadSporeEntity::new, MobCategory.MISC)
                    .sized(DryadSporeEntity.SIZE, DryadSporeEntity.SIZE).noSave().fireImmune()
                    .clientTrackingRange(2).updateInterval(2)
                    .setShouldReceiveVelocityUpdates(false)
                    .build(JeeCore.MOD_ID + ":dryad_spore"));

    public static final DeferredHolder<EntityType<?>, EntityType<IgnitionFireballEntity>> IGNITION_FIREBALL =
            ENTITIES.register("ignition_fireball", () -> EntityType.Builder
                    .<IgnitionFireballEntity>of(IgnitionFireballEntity::new, MobCategory.MISC)
                    .sized(0.26f, 0.26f).noSave().fireImmune().clientTrackingRange(4).updateInterval(1)
                    .build(JeeCore.MOD_ID + ":ignition_fireball"));

    private ModEntities() {}
}
