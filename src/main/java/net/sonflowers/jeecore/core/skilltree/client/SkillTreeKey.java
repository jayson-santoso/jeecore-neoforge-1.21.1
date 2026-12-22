package net.sonflowers.jeecore.core.skilltree.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.core.client.KeyBindings;
import net.sonflowers.jeecore.core.gene.GeneHelper;
import net.sonflowers.jeecore.core.skilltree.ClientSkills;
import org.lwjgl.glfw.GLFW;

/** Opens the skill tree. */
public final class SkillTreeKey {
    static final KeyMapping KEY = new KeyMapping("key.jeecore.skill_tree", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, KeyBindings.CATEGORY);

    private SkillTreeKey() {}

    @EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
    static final class Register {
        @SubscribeEvent
        static void keys(RegisterKeyMappingsEvent event) {
            event.register(KEY);
        }
    }

    @EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
    static final class Press {
        @SubscribeEvent
        static void tick(ClientTickEvent.Post event) {
            boolean pressed = false;
            while (KEY.consumeClick()) pressed = true;
            Minecraft mc = Minecraft.getInstance();
            if (!pressed || mc.player == null || mc.screen != null) return;
            String origin = GeneHelper.getPlayerGene(mc.player).getSerializedName();
            if (ClientSkills.active() && !ClientSkills.tree().of(origin).isEmpty()) mc.setScreen(new SkillTreeScreen(origin));
            else mc.player.displayClientMessage(Component.translatable("message.jeecore.skill_tree.none"), true);
        }
    }
}
