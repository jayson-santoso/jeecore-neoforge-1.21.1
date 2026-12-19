package net.sonflowers.jeecore.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.sonflowers.jeecore.gene.dryad.client.DryadSnareCastRendering;
import net.sonflowers.jeecore.gene.dryad.client.DryadThrowClient;
import net.sonflowers.jeecore.gene.dryad.client.DryadThrowRendering;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class DryadFirstPersonThrowMixin {
    // The throw arm is drawn even when vanilla's held-item selection omits the offhand.
    @Inject(method = "renderHandsWithItems", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"))
    private void jeecore$drawThrowArm(float partial, PoseStack pose, MultiBufferSource.BufferSource buffers,
                                      LocalPlayer player, int light, CallbackInfo callback) {
        if (DryadSnareCastRendering.isCasting(player, partial)) {
            DryadSnareCastRendering.render(player, partial, pose, buffers, light);
        } else {
            DryadThrowRendering.renderFirstPersonArm(player, partial, pose, buffers, light);
        }
    }

    @Inject(method = "renderMapHand", at = @At("HEAD"), cancellable = true)
    private void jeecore$hideMapOffhand(PoseStack pose, MultiBufferSource buffers, int light,
                                        HumanoidArm side, CallbackInfo callback) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null && side == player.getMainArm().getOpposite()
                && DryadThrowClient.pose(player, minecraft.getTimer().getGameTimeDeltaPartialTick(true)) != null) {
            callback.cancel();
        }
    }
}
