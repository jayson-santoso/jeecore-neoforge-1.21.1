package net.sonflowers.jeecore.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.sonflowers.jeecore.JeeCore;

/** Draws a tintable mask using the bright portions of the vanilla nausea texture. */
public final class NauseaOverlay {
    private static final ResourceLocation NAUSEA = ResourceLocation.withDefaultNamespace("textures/misc/nausea.png");
    private static final ResourceLocation MASK = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "white_nausea");
    private static final ResourceLocation VIGNETTE = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "nausea_vignette");
    private static boolean ready;
    private static boolean vignetteReady;

    private NauseaOverlay() {}

    public static float swell(float age, float duration) {
        if (age < 0 || age >= duration) return 0;
        float time = age / duration;
        float phase = time < 0.4f ? time / 0.4f : (1 - time) / 0.6f;
        return phase * phase * (3 - 2 * phase);
    }

    public static void render(GuiGraphics graphics, float red, float green, float blue, float alpha) {
        render(graphics, red, green, blue, alpha, false);
    }

    public static void renderVignette(GuiGraphics graphics, float red, float green, float blue, float alpha) {
        render(graphics, red, green, blue, alpha, true);
    }

    private static void render(GuiGraphics graphics, float red, float green, float blue, float alpha,
                               boolean vignette) {
        Minecraft minecraft = Minecraft.getInstance();
        alpha *= minecraft.options.screenEffectScale().get().floatValue();
        if (alpha <= 0.001f || !prepareMask(minecraft, vignette)) return;

        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(red, green, blue, alpha);
        graphics.blit(vignette ? VIGNETTE : MASK, 0, 0, 0, 0, width, height, width, height);
        graphics.flush();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    private static boolean prepareMask(Minecraft minecraft, boolean vignette) {
        if (vignette ? vignetteReady : ready) return true;
        try (var stream = minecraft.getResourceManager().open(NAUSEA)) {
            NativeImage image = NativeImage.read(stream);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int pixel = image.getPixelRGBA(x, y);
                    int brightness = Math.max(pixel & 255, Math.max(pixel >>> 8 & 255, pixel >>> 16 & 255));
                    int alpha = brightness * (pixel >>> 24) / 255;
                    if (vignette) {
                        double nx = 2.0 * (x + 0.5) / image.getWidth() - 1;
                        double ny = 2.0 * (y + 0.5) / image.getHeight() - 1;
                        double edge = Mth.clamp((Math.hypot(nx, ny) - 0.42) / 0.52, 0, 1);
                        double fade = edge * edge * (3 - 2 * edge);
                        alpha = (int) Math.round(fade * (46 + 0.72 * alpha));
                    }
                    image.setPixelRGBA(x, y, (alpha << 24) | 0xFFFFFF);
                }
            }
            DynamicTexture texture = new DynamicTexture(image);
            if (vignette) texture.setFilter(true, false);
            minecraft.getTextureManager().register(vignette ? VIGNETTE : MASK, texture);
            if (vignette) vignetteReady = true;
            else ready = true;
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }
}
