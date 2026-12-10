package net.sonflowers.jeecore.gene.terragolem.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.sonflowers.jeecore.core.client.ClientHudState;

public final class TerraArmorHeartsHud {
    static final float CONVERSION_DRAIN_TICKS = 14;
    private static final int HEART_SIZE = 9;
    private static final ResourceLocation CONTAINER = ResourceLocation.withDefaultNamespace("hud/heart/container");
    private static final ResourceLocation FULL = ResourceLocation.withDefaultNamespace("hud/heart/full");
    private static final ResourceLocation HALF = ResourceLocation.withDefaultNamespace("hud/heart/half");
    private static final int[] HEAT_COLORS = {
            0xFFA94224, 0xFFFFB052, 0xFFFFA13D, 0xFFFF8732, 0xFFF96629,
            0xFFE74B29, 0xFFCB3426, 0xFFA92D24, 0xFF84241C
    };
    private static int targetX;
    private static int targetY;

    private TerraArmorHeartsHud() {}

    public static void render(GuiGraphics graphics, Player player, int x, int y, int rowSpacing,
                              int firstSlot, int absorptionPoints) {
        int heartCount = (absorptionPoints + 1) / 2;
        int targetSlot = firstSlot + Math.max(0, (heartCount - 1) / 2);
        targetX = x + targetSlot % 10 * 8 + 4;
        targetY = y - targetSlot / 10 * rowSpacing + 4;
        if (heartCount == 0) return;

        long time = player.level().getGameTime();
        double frameTime = time + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        float age = (float) ClientHudState.getTerraArmorConversionAge(frameTime);
        float pendingPoints = ClientHudState.getTerraArmorGrantedPoints() * remainingConversion(age);
        float visiblePoints = Math.max(0, absorptionPoints - pendingPoints);
        var sprites = Minecraft.getInstance().getGuiSprites();
        TextureAtlasSprite containerSprite = sprites.getSprite(CONTAINER);
        TextureAtlasSprite fullSprite = sprites.getSprite(FULL);
        TextureAtlasSprite halfSprite = sprites.getSprite(HALF);
        graphics.drawManaged(() -> {
            for (int index = heartCount - 1; index >= 0; index--) {
                int slot = firstSlot + index;
                boolean half = absorptionPoints - index * 2 == 1;
                float fill = Mth.clamp((visiblePoints - index * 2) / (half ? 1 : 2), 0, 1);
                if (fill <= 0) continue;
                int shine = Math.floorMod(time - index * 2L, 45);
                drawHeart(graphics, x + slot % 10 * 8, y - slot / 10 * rowSpacing,
                        containerSprite, half ? halfSprite : fullSprite, fill, shine);
            }
        });
    }

    static int targetX() { return targetX; }
    static int targetY() { return targetY; }

    static float remainingConversion(float tick) {
        float progress = Mth.clamp(tick / CONVERSION_DRAIN_TICKS, 0, 1);
        return 1 - progress * progress * (3 - 2 * progress);
    }

    private static void drawHeart(GuiGraphics graphics, int x, int y, TextureAtlasSprite container,
                                  TextureAtlasSprite heart, float fill, int shine) {
        float containerOpacity = Math.min(1, fill * 2.5f);
        for (int row = 0; row < HEART_SIZE; row++) {
            boolean rowFilled = fill >= Math.max(0, 7 - row) / 6f;
            for (int col = 0; col < HEART_SIZE; col++) {
                int pixel = rowFilled ? sample(heart, col, row) : 0;
                int alpha = pixel >>> 24;
                int rgb;
                if (alpha > 0) {
                    int green = (pixel >>> 8) & 255;
                    int red = pixel & 255;
                    if (shine == row + col) rgb = 0xFFFFE7AC;
                    else if (green >= 150) rgb = 0xFFFFCA6E;
                    else if (red < 220) rgb = 0xFFB13C25;
                    else rgb = HEAT_COLORS[row];
                } else {
                    pixel = sample(container, col, row);
                    alpha = Math.round((pixel >>> 24) * containerOpacity);
                    if (alpha == 0) continue;
                    rgb = (pixel & 255) == 0 ? 0xFF381811 : 0xFF261917;
                }
                graphics.fill(x + col, y + row, x + col + 1, y + row + 1, (alpha << 24) | (rgb & 0xFFFFFF));
            }
        }
    }

    private static int sample(TextureAtlasSprite sprite, int x, int y) {
        return sprite.getPixelRGBA(0, x * sprite.contents().width() / HEART_SIZE,
                y * sprite.contents().height() / HEART_SIZE);
    }
}
