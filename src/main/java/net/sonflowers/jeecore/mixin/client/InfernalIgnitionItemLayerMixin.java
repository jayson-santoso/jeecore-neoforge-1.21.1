package net.sonflowers.jeecore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.sonflowers.jeecore.gene.infernal.client.InfernalChargeVfxRenderer;
import net.sonflowers.jeecore.gene.infernal.server.RageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerItemInHandLayer.class)
abstract class InfernalIgnitionItemLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void jeecore$hideItemOverIgnitedArm(LivingEntity entity, ItemStack item, ItemDisplayContext display,
                                               HumanoidArm arm, PoseStack pose, MultiBufferSource buffers,
                                               int light, CallbackInfo callback) {
        if (entity instanceof Player player && arm == player.getMainArm().getOpposite()
                && !player.isInvisible() && !player.isSpectator() && !RageManager.isRaging(player.getUUID())
                && InfernalChargeVfxRenderer.isIgnitionArmed(player)) {
            callback.cancel();
        }
    }
}
