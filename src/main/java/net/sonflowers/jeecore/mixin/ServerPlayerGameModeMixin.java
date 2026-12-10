package net.sonflowers.jeecore.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemCoalMinerHandler;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemCarryManager;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemRepairManager;
import net.sonflowers.jeecore.gene.terragolem.server.TerraArmorExcavation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Observes successful block removal so Terragolem mining bonuses and repair interruptions
 * require the block to actually break.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Shadow @Final protected ServerPlayer player;

    @Inject(method = "useItem", at = @At("RETURN"))
    private void jeecore$noteItemUse(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                     CallbackInfoReturnable<InteractionResult> callback) {
        if (callback.getReturnValue() != InteractionResult.PASS) TerragolemCarryManager.noteNormalUse(player);
    }

    // NeoForge adds removeBlock; it has no vanilla obfuscation mapping.
    @Inject(method = "removeBlock", at = @At("RETURN"), remap = false)
    private void jeecore$onBlockRemoved(BlockPos pos, BlockState state, boolean canHarvest,
                                       CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            TerragolemRepairManager.interrupt(player);
            TerragolemCoalMinerHandler.onBlockRemoved(player, pos, state);
        }
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void jeecore$rememberMiningTool(BlockPos pos, CallbackInfoReturnable<Boolean> cir,
                                          @Share("excavationTool") LocalRef<ItemStack> tool) {
        ItemStack held = player.getMainHandItem();
        tool.set(held.isEmpty() ? ItemStack.EMPTY : held);
    }

    @ModifyExpressionValue(method = "destroyBlock", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;removeBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Z"),
            require = 2)
    private boolean jeecore$recordRemoval(boolean removed, @Share("excavationRemoved") LocalBooleanRef result) {
        result.set(removed);
        return removed;
    }

    // The initiating break must finish its drops and tool handling before adjacent blocks use the tool.
    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void jeecore$excavateAfterBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir,
                                           @Share("excavationRemoved") LocalBooleanRef removed,
                                           @Share("excavationTool") LocalRef<ItemStack> tool) {
        if (removed.get()) TerraArmorExcavation.onBlockBroken(player, pos, tool.get());
    }
}
