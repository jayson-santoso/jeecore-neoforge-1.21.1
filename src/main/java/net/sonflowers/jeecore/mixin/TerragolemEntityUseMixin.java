package net.sonflowers.jeecore.mixin;

import net.minecraft.advancements.critereon.PlayerInteractTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemCarryManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerInteractTrigger.class)
public abstract class TerragolemEntityUseMixin {
    // The server invokes this trigger after a normal entity interaction consumed the action.
    @Inject(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"))
    private void jeecore$noteEntityUse(ServerPlayer player, ItemStack stack, Entity target, CallbackInfo callback) {
        TerragolemCarryManager.noteNormalUse(player);
    }
}
