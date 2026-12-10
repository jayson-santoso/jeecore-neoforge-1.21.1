package net.sonflowers.jeecore.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.sonflowers.jeecore.core.client.ClientHudState;
import net.sonflowers.jeecore.gene.terragolem.client.TerraArmorHeartsHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class TerraArmorHeartsMixin {
    @Shadow
    public int leftHeight;

    @Inject(method = "renderHearts", at = @At("TAIL"))
    private void jeecore$renderTerraArmorHearts(GuiGraphics graphics, Player player, int x, int y,
                                                int rowSpacing, int offset, float maxHealth, int currentHealth,
                                                int displayHealth, int nativeAbsorption, boolean highlight,
                                                CallbackInfo callback) {
        if (player != Minecraft.getInstance().player) return;
        int shieldPoints = ClientHudState.getTerraArmorAbsorptionPoints();
        if (shieldPoints == 0) return;

        int firstSlot = Mth.ceil(maxHealth / 2) + (nativeAbsorption + 1) / 2;
        int vanillaRows = Mth.ceil((maxHealth + nativeAbsorption) / 20);
        int totalRows = (firstSlot + (shieldPoints + 1) / 2 + 9) / 10;
        // Leave extra space for the armor icons and any later left-side HUD layers.
        leftHeight += Math.max(0, totalRows - vanillaRows) * rowSpacing;

        TerraArmorHeartsHud.render(graphics, player, x, y, rowSpacing, firstSlot, shieldPoints);
    }
}
