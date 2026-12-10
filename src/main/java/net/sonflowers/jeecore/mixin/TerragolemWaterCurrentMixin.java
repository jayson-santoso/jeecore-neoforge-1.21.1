package net.sonflowers.jeecore.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.fluids.FluidType;
import net.sonflowers.jeecore.gene.terragolem.TerragolemWaterMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class TerragolemWaterCurrentMixin {
    @WrapOperation(method = "updateFluidHeightAndDoFluidPushing()V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;isPushedByFluid(Lnet/neoforged/neoforge/fluids/FluidType;)Z"),
            remap = false)
    private boolean jeecore$preventWaterCurrentPush(Entity entity, FluidType fluid, Operation<Boolean> original) {
        return !(fluid == NeoForgeMod.WATER_TYPE.value() && TerragolemWaterMovement.isTerragolem(entity))
                && original.call(entity, fluid);
    }

    @Inject(method = {"onAboveBubbleCol", "onInsideBubbleColumn"}, at = @At("HEAD"), cancellable = true)
    private void jeecore$preventBubbleColumnPush(boolean downwards, CallbackInfo callback) {
        if (TerragolemWaterMovement.isTerragolem((Entity) (Object) this)) callback.cancel();
    }
}
