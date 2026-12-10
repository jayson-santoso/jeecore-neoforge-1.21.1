package net.sonflowers.jeecore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FogRenderer.class)
abstract class RageFogRendererMixin {
    @WrapOperation(method = "setupColor",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private static boolean jeecore$recognizeRageVision(LivingEntity entity, Holder<MobEffect> effect,
                                                      Operation<Boolean> original) {
        return (effect == MobEffects.NIGHT_VISION && jeecore$hasRageVision(entity)) || original.call(entity, effect);
    }

    @WrapOperation(method = "setupColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private static float jeecore$scaleRageVision(LivingEntity entity, float partialTick, Operation<Float> original) {
        return jeecore$hasRageVision(entity) ? 1.0f : original.call(entity, partialTick);
    }

    @Unique
    private static boolean jeecore$hasRageVision(LivingEntity entity) {
        return entity instanceof LocalPlayer && entity.isAlive() && RageManager.isRaging(entity.getUUID());
    }
}
