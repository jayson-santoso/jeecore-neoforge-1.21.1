package net.sonflowers.jeecore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.sonflowers.jeecore.gene.dryad.client.DryadThrowClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
public abstract class DryadThrowItemLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void jeecore$showFruitInOffhand(LivingEntity entity, ItemStack item, ItemDisplayContext display,
                                            HumanoidArm arm, PoseStack pose, MultiBufferSource buffers,
                                            int light, CallbackInfo callback) {
        if (!(entity instanceof Player player) || arm != player.getMainArm().getOpposite()) return;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        DryadThrowClient.Pose animation = DryadThrowClient.pose(player, partial);
        if (animation != null && animation.hasFruit()) callback.cancel();
    }
}
