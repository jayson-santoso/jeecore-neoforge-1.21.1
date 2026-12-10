package net.sonflowers.jeecore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.sonflowers.jeecore.gene.infernal.client.InfernalIgnitionArmLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class InfernalIgnitionFirstPersonArmMixin {
    @Inject(method = "renderHand", at = @At("TAIL"))
    private void jeecore$renderIgnitionMask(PoseStack pose, MultiBufferSource buffers, int light,
                                           AbstractClientPlayer player, ModelPart arm, ModelPart sleeve,
                                           CallbackInfo callback) {
        PlayerRenderer renderer = (PlayerRenderer) (Object) this;
        InfernalIgnitionArmLayer.renderFirstPerson(pose, buffers, player, arm, arm == renderer.getModel().rightArm);
    }
}
