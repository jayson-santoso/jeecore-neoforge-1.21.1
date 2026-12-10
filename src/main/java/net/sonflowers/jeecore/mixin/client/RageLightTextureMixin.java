package net.sonflowers.jeecore.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightTexture.class)
abstract class RageLightTextureMixin {
    // Feed vanilla's night-vision lighting without creating a status effect or HUD icon.
    @WrapOperation(method = "updateLightTexture",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean jeecore$recognizeRageVision(LocalPlayer player, Holder<MobEffect> effect, Operation<Boolean> original) {
        return (effect == MobEffects.NIGHT_VISION && player.isAlive() && RageManager.isRaging(player.getUUID()))
                || original.call(player, effect);
    }

    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float jeecore$scaleRageVision(LivingEntity entity, float partialTick, Operation<Float> original) {
        return entity.isAlive() && RageManager.isRaging(entity.getUUID()) ? 1.0f : original.call(entity, partialTick);
    }
}
