package net.sonflowers.jeecore.core.skilltree.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.skilltree.ClientSkills;
import net.sonflowers.jeecore.core.skilltree.SkillNetwork;
import net.sonflowers.jeecore.core.skilltree.SkillTree;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The skill tree of one Origin. PLACEHOLDER ART: the panel, frames, tiles, item icons and sounds are all vanilla. The
 * ability unlocks use the drawn ability icons.
 */
public final class SkillTreeScreen extends Screen {
    private static final ResourceLocation PANEL = ResourceLocation.withDefaultNamespace("popup/background");
    private static final ResourceLocation TILE = ResourceLocation.withDefaultNamespace("textures/block/deepslate_tiles.png");
    private static final ResourceLocation SHARD = ResourceLocation.fromNamespaceAndPath("jeepack", "elemental_shard");
    private static final int NODE = 26, COLUMN = 60, ROW = 46, MARGIN = 10, HEADER = 24, PAD = 12;

    private final String origin;
    private final List<SkillTree.Node> nodes;
    private final ItemStack shard = BuiltInRegistries.ITEM.getOptional(SHARD).map(ItemStack::new).orElse(ItemStack.EMPTY);
    private int left, top, right, bottom, minX, contentHeight;
    private double scroll;
    /** The upgrade that waits for the server's answer, and the answer count when it was clicked. */
    private String waiting = "";
    private int askedAt;

    SkillTreeScreen(String origin) {
        super(Component.translatable("screen.jeecore.skill_tree", Gene.fromString(origin).getDisplayComponent()));
        this.origin = origin;
        this.nodes = ClientSkills.tree().of(origin);
        // The shard balance can have changed since the last answer.
        PacketDistributor.sendToServer(new SkillNetwork.Buy(""));
    }

    @Override
    protected void init() {
        minX = nodes.stream().mapToInt(SkillTree.Node::x).min().orElse(0);
        int columns = nodes.stream().mapToInt(SkillTree.Node::x).max().orElse(0) - minX;
        int rows = nodes.stream().mapToInt(SkillTree.Node::y).max().orElse(0);
        contentHeight = rows * ROW + NODE + 12 + 2 * PAD;
        int titleWidth = font.width(title) + 80;
        int panelWidth = Math.min(width - 2 * MARGIN, Math.max(titleWidth, columns * COLUMN + NODE + 60));
        int panelHeight = Math.min(height - 2 * MARGIN, contentHeight + HEADER + 6);
        left = (width - panelWidth) / 2;
        right = left + panelWidth;
        top = (height - panelHeight) / 2;
        bottom = top + panelHeight;
        scrollTo(scroll);
    }

    private void scrollTo(double value) {
        scroll = Mth.clamp(value, 0, Math.max(0, contentHeight - (bottom - 6 - top - HEADER)));
    }

    private int nodeX(SkillTree.Node node) {
        int columns = nodes.stream().mapToInt(SkillTree.Node::x).max().orElse(0) - minX;
        return (left + right) / 2 - columns * COLUMN / 2 + (node.x() - minX) * COLUMN - NODE / 2;
    }

    private int nodeY(SkillTree.Node node) {
        return top + HEADER + PAD + node.y() * ROW - (int) scroll;
    }

    private SkillTree.Node at(double x, double y) {
        if (x < left + 6 || x >= right - 6 || y < top + HEADER || y >= bottom - 6) return null;
        for (SkillTree.Node node : nodes) {
            int nx = nodeX(node), ny = nodeY(node);
            if (x >= nx && x < nx + NODE && y >= ny && y < ny + NODE) return node;
        }
        return null;
    }

    private static boolean canBuy(SkillTree.Node node) {
        Set<String> owned = ClientSkills.owned();
        return !owned.contains(node.id()) && SkillTree.open(node, owned) && ClientSkills.balance() >= node.price();
    }

    @Override
    public void tick() {
        if (!ClientSkills.active()) onClose();
        if (!waiting.isEmpty() && ClientSkills.answers() != askedAt) {
            if (ClientSkills.owned().contains(waiting)) play(SoundEvents.PLAYER_LEVELUP, 1.2f);
            waiting = "";
        }
    }

    private void play(net.minecraft.sounds.SoundEvent sound, float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.5f));
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        SkillTree.Node node = button == 0 ? at(x, y) : null;
        if (node == null) return super.mouseClicked(x, y, button);
        if (!waiting.isEmpty() || ClientSkills.owned().contains(node.id())) return true;
        if (canBuy(node)) {
            waiting = node.id();
            askedAt = ClientSkills.answers();
            PacketDistributor.sendToServer(new SkillNetwork.Buy(node.id()));
            play(SoundEvents.UI_BUTTON_CLICK.value(), 1);
        } else {
            play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        scrollTo(scroll - vertical * 20);
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        scrollTo(scroll - dy);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (SkillTreeKey.KEY.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blitSprite(PANEL, left, top, right - left, bottom - top);
        graphics.enableScissor(left + 6, top + HEADER, right - 6, bottom - 6);
        graphics.setColor(0.35f, 0.35f, 0.4f, 1);
        for (int y = top + HEADER - (int) scroll % 16; y < bottom; y += 16) {
            for (int x = left + 6; x < right; x += 16) graphics.blit(TILE, x, y, 0, 0, 16, 16, 16, 16);
        }
        graphics.setColor(1, 1, 1, 1);
        graphics.disableScissor();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, left + 9, top + 9, 0xFF000000 | Gene.fromString(origin).getColor(), true);
        String balance = Integer.toString(ClientSkills.balance());
        int balanceX = right - 9 - font.width(balance);
        graphics.drawString(font, balance, balanceX, top + 9, 0xFFFFFFFF, true);
        graphics.renderItem(shard, balanceX - 19, top + 4);

        graphics.enableScissor(left + 6, top + HEADER, right - 6, bottom - 6);
        for (SkillTree.Node node : nodes) drawLines(graphics, node);
        for (SkillTree.Node node : nodes) drawNode(graphics, node);
        graphics.disableScissor();

        SkillTree.Node hovered = at(mouseX, mouseY);
        if (hovered != null) graphics.renderTooltip(font, tooltip(hovered), mouseX, mouseY);
    }

    private void drawLines(GuiGraphics graphics, SkillTree.Node node) {
        Set<String> owned = ClientSkills.owned();
        int x = nodeX(node) + NODE / 2, y = nodeY(node);
        for (String id : node.after()) {
            SkillTree.Node before = ClientSkills.tree().node(id);
            if (before == null) continue;
            int color = !owned.contains(id) ? 0xFF55555F : owned.contains(node.id()) ? 0xFFFFC94A : 0xFFE8E8F0;
            int fromX = nodeX(before) + NODE / 2, fromY = nodeY(before) + NODE / 2, turn = y - 7;
            graphics.fill(fromX - 1, fromY, fromX + 1, turn + 1, color);
            graphics.fill(Math.min(fromX, x) - 1, turn - 1, Math.max(fromX, x) + 1, turn + 1, color);
            graphics.fill(x - 1, turn - 1, x + 1, y + 2, color);
        }
    }

    private void drawNode(GuiGraphics graphics, SkillTree.Node node) {
        int x = nodeX(node), y = nodeY(node);
        boolean owned = ClientSkills.owned().contains(node.id());
        boolean open = owned || SkillTree.open(node, ClientSkills.owned());
        graphics.blitSprite(ResourceLocation.withDefaultNamespace("advancements/" + (node.major() ? "challenge" : "task")
                + (owned ? "_frame_obtained" : "_frame_unobtained")), x, y, NODE, NODE);
        if (node.icon().endsWith(".png")) {
            graphics.blit(ResourceLocation.parse(node.icon()), x + 5, y + 5, 0, 0, 16, 16, 16, 16);
        } else {
            graphics.renderItem(new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(node.icon()))
                    .orElse(Items.BARRIER)), x + 5, y + 5);
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200); // Above the item icons.
        if (!open || node.id().equals(waiting)) graphics.fill(x + 3, y + 3, x + NODE - 3, y + NODE - 3, 0xA0101018);
        if (!owned) {
            String price = Integer.toString(node.price());
            int color = !open ? 0xFF8A8A94 : ClientSkills.balance() >= node.price() ? 0xFF7CF08A : 0xFFFF7A6B;
            graphics.drawString(font, price, x + NODE - font.width(price) + 1, y + NODE - 7, color, true);
        }
        graphics.pose().popPose();
    }

    private List<FormattedCharSequence> tooltip(SkillTree.Node node) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(Component.literal(node.name()).withStyle(node.major() ? ChatFormatting.GOLD : ChatFormatting.WHITE)
                .getVisualOrderText());
        lines.add(Component.translatable("screen.jeecore.skill_tree." + (node.major() ? "major" : "minor"))
                .withStyle(ChatFormatting.DARK_GRAY).getVisualOrderText());
        lines.addAll(font.split(Component.literal(node.text()).withStyle(ChatFormatting.GRAY), 170));
        int missing = node.price() - ClientSkills.balance();
        Component status;
        if (ClientSkills.owned().contains(node.id()))
            status = Component.translatable("screen.jeecore.skill_tree.owned").withStyle(ChatFormatting.GREEN);
        else if (!SkillTree.open(node, ClientSkills.owned()))
            status = Component.translatable("screen.jeecore.skill_tree.closed").withStyle(ChatFormatting.RED);
        else if (missing > 0)
            status = Component.translatable("screen.jeecore.skill_tree.missing", node.price(), missing).withStyle(ChatFormatting.RED);
        else status = Component.translatable("screen.jeecore.skill_tree.buy", node.price()).withStyle(ChatFormatting.GREEN);
        lines.addAll(font.split(status, 170));
        return lines;
    }
}
