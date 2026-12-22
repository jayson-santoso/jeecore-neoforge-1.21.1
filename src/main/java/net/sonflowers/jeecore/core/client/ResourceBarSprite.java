package net.sonflowers.jeecore.core.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.sonflowers.jeecore.JeeCore;

/**
 * Draws the pixel-art resource bars. The fill level picks one of 32 frames (0 empty, 31 full); the
 * smoke puffs beside the bar loop on their own clock so the bar stays alive at a steady level.
 */
public final class ResourceBarSprite {
    private static final ResourceLocation PUFFS = texture("bar_puffs");
    private static final int FRAME = 32;
    private static final int BAR_FRAMES = 32;
    private static final int PUFF_FRAMES = 8;
    private static final int TICKS_PER_PUFF_FRAME = 2;
    private static final int SCALE = 2;
    private static final int BOTTOM_MARGIN = 12;

    /** On-screen size and center of the fillable column, for effects that start at the fill line. */
    public static final int FILL_HEIGHT = 30 * SCALE;
    private static final int FILL_CENTER = 16 * SCALE;
    private static final int FILL_BOTTOM = 31 * SCALE;

    private ResourceBarSprite() {}

    public static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "textures/gui/hud/" + name + ".png");
    }

    private static int left(GuiGraphics graphics) {
        return graphics.guiWidth() - FRAME * SCALE;
    }

    private static int top(GuiGraphics graphics) {
        return graphics.guiHeight() - BOTTOM_MARGIN - FRAME * SCALE;
    }

    public static int fillCenterX(GuiGraphics graphics) {
        return left(graphics) + FILL_CENTER;
    }

    public static int fillBottomY(GuiGraphics graphics) {
        return top(graphics) + FILL_BOTTOM;
    }

    static int frame(float fill) {
        if (!(fill > 0)) return 0;
        // Frame 1 has no liquid yet, so any amount above zero starts at frame 2.
        return Math.max(2, Math.min(BAR_FRAMES - 1, (int) (fill * (BAR_FRAMES - 1))));
    }

    static int puffFrame(double gameTime) {
        return (int) Math.floorMod((long) (gameTime / TICKS_PER_PUFF_FRAME), (long) PUFF_FRAMES);
    }

    /** Draws the bar at the lower right. The tint multiplies the bar art; puffs keep their colors. */
    public static void draw(GuiGraphics graphics, ResourceLocation bar, float fill, double gameTime,
                            boolean puffs, float red, float green, float blue, float shakeX, float shakeY) {
        int frame = frame(fill);
        graphics.pose().pushPose();
        graphics.pose().translate(left(graphics) + shakeX, top(graphics) + shakeY, 0);
        graphics.pose().scale(SCALE, SCALE, 1);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(red, green, blue, 1);
        graphics.blit(bar, 0, 0, frame * FRAME, 0, FRAME, FRAME, BAR_FRAMES * FRAME, FRAME);
        graphics.setColor(1, 1, 1, 1);
        if (puffs && frame > 0) {
            graphics.blit(PUFFS, 0, 0, puffFrame(gameTime) * FRAME, 0, FRAME, FRAME, PUFF_FRAMES * FRAME, FRAME);
        }
        RenderSystem.disableBlend();
        graphics.pose().popPose();
    }
}
