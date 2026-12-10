package net.sonflowers.jeecore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import net.sonflowers.jeecore.gene.terragolem.TerragolemWaterMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class TerragolemWaterMovementMixin {
    // The first fluid check is the water branch. Leave the lava branch intact.
    @ModifyExpressionValue(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isAffectedByFluids()Z", ordinal = 0))
    private boolean jeecore$useLandTravelInWater(boolean affectedByFluids) {
        return affectedByFluids && !jeecore$usesGroundMovement();
    }

    @ModifyExpressionValue(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getGravity()D"))
    private double jeecore$reduceWaterGravity(double gravity) {
        return jeecore$usesGroundMovement() ? gravity * TerragolemWaterMovement.GRAVITY_MULTIPLIER : gravity;
    }

    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 jeecore$slowWaterMovement(Vec3 input) {
        double speed = TerragolemWaterMovement.MOVEMENT_MULTIPLIER;
        return jeecore$usesGroundMovement() ? input.multiply(speed, 0, speed) : input;
    }

    // Keep vanilla's ground check and jump cooldown by bypassing both water jump tests.
    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getMaxHeightFluidType()Lnet/neoforged/neoforge/fluids/FluidType;"))
    private FluidType jeecore$useGroundJumpFluid(FluidType fluid) {
        return jeecore$usesGroundMovement() ? NeoForgeMod.EMPTY_TYPE.value() : fluid;
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;isInWater()Z"))
    private boolean jeecore$requireFootingForWaterJump(boolean inWater) {
        return inWater && !jeecore$usesGroundMovement();
    }

    private boolean jeecore$usesGroundMovement() {
        return TerragolemWaterMovement.usesGroundMovement((LivingEntity) (Object) this);
    }
}
