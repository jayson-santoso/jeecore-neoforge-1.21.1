package net.sonflowers.jeecore.gene.terragolem.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.sonflowers.jeecore.JeeCore;
import org.lwjgl.glfw.GLFW;

/** Reads held buttons without the conflict-context and modifier checks used to start an action. */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerragolemPhysicalInput {
    private static final Set<Integer> DOWN_SCAN_CODES = new HashSet<>();

    private TerragolemPhysicalInput() {}

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_RELEASE) DOWN_SCAN_CODES.remove(event.getScanCode());
        else if (event.getAction() == GLFW.GLFW_PRESS) DOWN_SCAN_CODES.add(event.getScanCode());
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {
        if (!Minecraft.getInstance().isWindowActive()) DOWN_SCAN_CODES.clear();
    }

    public static boolean isDown(Minecraft minecraft, KeyMapping mapping) {
        return isDown(minecraft, mapping.getKey());
    }

    public static boolean isDown(Minecraft minecraft, InputConstants.Key key) {
        if (key.equals(InputConstants.UNKNOWN)) return false;
        long window = minecraft.getWindow().getWindow();
        return switch (key.getType()) {
            case KEYSYM -> InputConstants.isKeyDown(window, key.getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
            case SCANCODE -> DOWN_SCAN_CODES.contains(key.getValue());
        };
    }
}
