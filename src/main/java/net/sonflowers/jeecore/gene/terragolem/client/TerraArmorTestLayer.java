package net.sonflowers.jeecore.gene.terragolem.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.sonflowers.jeecore.JeeCore;
import net.sonflowers.jeecore.gene.terragolem.network.TerraArmorStatePayload;
import net.sonflowers.jeecore.gene.terragolem.TerraArmorAnimation;
import org.joml.Matrix4f;

/**
 * Renders assembling limb guards and a delayed face mask, including first-person bracers.
 * Client timelines clear with their world and do not create decorative server entities.
 */
@EventBusSubscriber(modid = JeeCore.MOD_ID, value = Dist.CLIENT)
public final class TerraArmorTestLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final Map<UUID, Timeline> STATES = new HashMap<>();
    private static final Map<PlayerSkin.Model, TerraArmorTestLayer> LAYERS = new java.util.EnumMap<>(PlayerSkin.Model.class);
    private static ClientLevel level;

    private final TerraArmorMesh[] plates = new TerraArmorMesh[5];
    private final List<List<Chunk>> chunks = new ArrayList<>();

    public record MaskOverlayState(float formationAge, float startupAge, float dropAge, int seed) {
        public boolean dropping() { return dropAge >= 0; }
    }

    private static final class Timeline {
        final TerraArmorStatePayload payload;
        float lastAge;
        boolean dropped;
        final Matrix4f[] firstPersonDrops = new Matrix4f[2];
        Timeline(TerraArmorStatePayload payload, long now) {
            this.payload = payload;
            lastAge = Math.max(0, now - payload.started());
        }
    }

    private static final class Chunk {
        final float x, y, z;
        final int index;
        final TerraArmorMesh part;
        Chunk(TerraArmorMesh part, float x, float y, float z, int index) {
            this.part = part; this.x = x; this.y = y; this.z = z; this.index = index;
        }
    }

    // Bone indices: body, right arm, left arm, right leg, left leg, head.
    private static final int[] BONES = {3, 4, 1, 2, 5};
    private final float[][] OFFSETS = new float[5][];
    private final float[][] SIZES = new float[5][3];

    public TerraArmorTestLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
        ResourceLocation resource = ResourceLocation.fromNamespaceAndPath(JeeCore.MOD_ID, "models/entity/terra-armor.json");
        try (var reader = new InputStreamReader(Minecraft.getInstance().getResourceManager().open(resource), StandardCharsets.UTF_8)) {
            var definition = JsonParser.parseReader(reader).getAsJsonObject();
            float textureWidth = definition.get("texture_width").getAsFloat();
            float textureHeight = definition.get("texture_height").getAsFloat();
            var groups = definition.getAsJsonArray("groups");
            if (groups.size() != plates.length) throw new IllegalArgumentException("Expected four guards and one mask");
            for (int i = 0; i < plates.length; i++) {
                var group = groups.get(i).getAsJsonObject();
                OFFSETS[i] = vector(group.getAsJsonArray("offset"));
                plates[i] = new TerraArmorMesh();
                chunks.add(new ArrayList<>());
                float[] boundsMin = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
                float[] boundsMax = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
                for (var entry : group.getAsJsonArray("boxes")) {
                    var box = entry.getAsJsonObject();
                    float[] min = vector(box.getAsJsonArray("from")), max = vector(box.getAsJsonArray("to"));
                    float[] size = new float[3];
                    for (int axis = 0; axis < 3; axis++) {
                        size[axis] = max[axis] - min[axis];
                        if (size[axis] <= 0) throw new IllegalArgumentException("Shell cuboid has invalid dimensions");
                        boundsMin[axis] = Math.min(boundsMin[axis], min[axis]);
                        boundsMax[axis] = Math.max(boundsMax[axis], max[axis]);
                    }
                    var faces = box.getAsJsonObject("faces");
                    plates[i].append(TerraArmorMesh.box(min, max, min, max, new float[3], faces, textureWidth, textureHeight));
                    int nx = Mth.ceil(size[0]/2), ny = Mth.ceil(size[1]/2), nz = Mth.ceil(size[2]/2);
                    for (int x = 0; x < nx; x++) for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) {
                        int[] cell = {x,y,z}, counts = {nx,ny,nz};
                        float[] lo = new float[3], hi = new float[3], center = new float[3];
                        for (int axis = 0; axis < 3; axis++) {
                            lo[axis] = min[axis] + size[axis]*cell[axis]/counts[axis];
                            hi[axis] = min[axis] + size[axis]*(cell[axis]+1)/counts[axis];
                            center[axis] = (lo[axis]+hi[axis])/2;
                        }
                        var mesh = TerraArmorMesh.box(min, max, lo, hi, center, faces, textureWidth, textureHeight);
                        chunks.get(i).add(new Chunk(mesh, center[0], center[1], center[2], chunks.get(i).size()));
                    }
                }
                for (int axis = 0; axis < 3; axis++) SIZES[i][axis] = boundsMax[axis]-boundsMin[axis];
            }
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException("Cannot load authored TerraArmor model", exception);
        }
    }

    private static float[] vector(JsonArray array) {
        return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                var layer = new TerraArmorTestLayer(renderer);
                LAYERS.put(skin, layer);
                renderer.addLayer(layer);
            }
        }
    }

    public static void receive(TerraArmorStatePayload payload) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null || !Float.isFinite(payload.from())) return;
        if (level != current) STATES.clear();
        level = current;
        if (!payload.forming() && payload.from() <= 0) STATES.remove(payload.playerId());
        else {
            STATES.put(payload.playerId(), new Timeline(payload, current.getGameTime()));
        }
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float yaw, float pitch) {
        Timeline timeline = STATES.get(player.getUUID());
        if (timeline == null || player.isInvisible() || player.isSpectator() || player.level() != level) return;
        TerraArmorStatePayload state = timeline.payload;
        if (!state.forming() && timeline.dropped) return;
        double now = level.getGameTime() + partialTick;
        float age = (float) (now - state.started());
        float formationAge = formationAge(state, now);
        if (formationAge <= 0) return;
        var model = getParentModel();
        ModelPart[] bones = {model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg, model.head};
        for (int i = 0; i < plates.length; i++) {
            ModelPart bone = bones[BONES[i]];
            float[] offset = OFFSETS[i];
            pose.pushPose();
            bone.translateAndRotate(pose);
            pose.translate(offset[0] / 16, offset[1] / 16, offset[2] / 16);
            drawGuard(pose, buffers, light, player, i, state, formationAge, !state.forming(), 1);
            pose.popPose();
        }
        if (!state.forming()) timeline.dropped = true;
    }

    private void drawGuard(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           int i, TerraArmorStatePayload state, float formationAge, boolean detach, float fade) {
        int seed = seed(state);
        int fullColor = ((int) (255 * fade) << 24) | 0xFFFFFF;
        List<TerraArmorDebris.Piece> detached = detach ? new ArrayList<>() : null;
        var origin = detach ? TerraArmorDebris.worldTransform(pose) : null;
        if (formationAge >= (i == 4 ? TerraArmorAnimation.MASK_END_TICKS : TerraArmorAnimation.DURATION_TICKS) - .001f) {
            // The settled mesh uses identical cuboids/UVs without per-chunk animation work.
            if (!detach) plates[i].render(pose, buffers, light, fullColor);
            else detached.add(new TerraArmorDebris.Piece(plates[i], origin, fullColor));
        } else for (Chunk chunk : chunks.get(i)) {
            float noise = TerraArmorAnimation.sectionNoise(seed, i, chunk.index);
            boolean heavyFace = i < 2 && chunk.z < -3.1f || i >= 2 && Math.abs(chunk.x) > 3.2f;
            float height = Mth.clamp((chunk.y + SIZES[i][1] / 2) / SIZES[i][1], 0, 1);
            float delay = TerraArmorAnimation.sectionDelay(i, seed, chunk.index,
                    Math.abs(chunk.x) / (SIZES[i][0] / 2), height, heavyFace);
            float localAge = formationAge - delay;
            if (localAge <= 0) continue;
            float reveal = TerraArmorAnimation.sectionReveal(localAge);
            float bounce = TerraArmorAnimation.sectionBounce(localAge);
            float size = .08f + .92f * reveal;
            float radial = .72f + .28f * reveal;
            pose.pushPose();
            pose.translate(chunk.x * radial / 16, (chunk.y + (1 - reveal) * .45f) / 16, chunk.z * radial / 16);
            pose.mulPose(Axis.XP.rotation((noise - .5f) * (1 - reveal) * .28f));
            pose.mulPose(Axis.ZP.rotation((.5f - noise) * (1 - reveal) * .22f));
            pose.scale(size * (1 + bounce), size * (1 + bounce * .65f), size * (1 + bounce));
            int alpha = (int) (255 * smooth(reveal * 3) * fade);
            if (!detach) chunk.part.render(pose, buffers, light, alpha << 24 | 0xFFFFFF);
            else detached.add(new TerraArmorDebris.Piece(chunk.part, TerraArmorDebris.worldTransform(pose), alpha << 24 | 0xFFFFFF));
            pose.popPose();
        }
        if (detach) TerraArmorDebris.capture(detached, origin, i % 2 == 0 ? -1 : 1,
                SIZES[i][1] / 32 * player.getScale() * .9375f, state.started(), light);
    }

    private static float formationAge(TerraArmorStatePayload state, double now) {
        return state.forming() ? (float) (now - state.started())
                : Math.max(0, state.started() - state.assemblyStarted());
    }

    public static void renderFirstPerson(PoseStack pose, MultiBufferSource buffers, int light,
                                         AbstractClientPlayer player, ModelPart arm, boolean right) {
        var minecraft = Minecraft.getInstance();
        boolean mainArm = right == (player.getMainArm() == HumanoidArm.RIGHT);
        if (mainArm ? !player.getMainHandItem().isEmpty() : !TerragolemCarryClient.isCarrying(player)) return;
        Timeline timeline = STATES.get(player.getUUID());
        var layer = LAYERS.get(player.getSkin().model());
        if (timeline == null || layer == null || level != minecraft.level || player.isInvisible() || player.isSpectator()) return;
        var state = timeline.payload;
        double now = level.getGameTime() + minecraft.getTimer().getGameTimeDeltaPartialTick(true);
        float age = (float) (now - state.started());
        if (!state.forming() && age >= TerraArmorAnimation.DROP_TICKS) return;
        int group = right ? 2 : 3;
        int side = right ? 1 : -1;
        float[] offset = layer.OFFSETS[group];
        pose.pushPose();
        arm.translateAndRotate(pose);
        pose.translate(offset[0]/16, offset[1]/16, offset[2]/16);
        if (state.forming()) {
            layer.drawGuard(pose, buffers, light, player, group, state, formationAge(state, now), false, 1);
        } else {
            int index = right ? 0 : 1;
            if (timeline.firstPersonDrops[index] == null) timeline.firstPersonDrops[index] = new Matrix4f(pose.last().pose());
            PoseStack drop = new PoseStack();
            drop.mulPose(timeline.firstPersonDrops[index]);
            // View-space gravity detaches the bracer from later equip/swing transforms.
            drop.last().pose().translateLocal(side * age * .018f, -.009f * age * age, .008f * age);
            drop.mulPose(Axis.ZP.rotation(side * age * .04f));
            float fade = 1 - Mth.clamp((age - 6)/8, 0, 1);
            layer.drawGuard(drop, buffers, light, player, group, state, formationAge(state, now), false, fade);
        }
        pose.popPose();
    }

    private static float smooth(float value) {
        return TerraArmorAnimation.smooth(value);
    }

    private static int seed(TerraArmorStatePayload state) {
        return (int) (state.playerId().getMostSignificantBits() ^ state.playerId().getLeastSignificantBits() ^ state.assemblyStarted());
    }

    public static MaskOverlayState localMaskOverlay(float partialTick) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level != level || !minecraft.player.isAlive()
                || minecraft.player.isSpectator() || minecraft.player.isInvisible()) return null;
        Timeline timeline = STATES.get(minecraft.player.getUUID());
        if (timeline == null) return null;
        var state = timeline.payload;
        double now = level.getGameTime() + partialTick;
        float age = formationAge(state, now);
        if (age <= TerraArmorAnimation.MASK_START_TICKS) return null;
        float dropAge = state.forming() ? -1 : (float) Math.max(0, now - state.started());
        if (dropAge >= TerraArmorAnimation.DROP_TICKS) return null;
        return new MaskOverlayState(age, age - TerraArmorAnimation.MASK_END_TICKS, dropAge, seed(state));
    }

    private static void dust(Timeline timeline, int group) {
        var player = level.getPlayerByUUID(timeline.payload.playerId());
        if (player == null || player.isInvisible() || player.isSpectator()) return;
        float side = group % 2 == 0 ? -1 : 1;
        double angle = Math.toRadians(player.yBodyRot);
        double x = Math.cos(angle) * side * player.getBbWidth() * .6;
        double z = Math.sin(angle) * side * player.getBbWidth() * .6;
        double y = player.getY() + player.getBbHeight() * (group < 2 ? .27 : group == 4 ? .9 : .5);
        if (group == 4) { x = -Math.sin(angle) * .35; z = Math.cos(angle) * .35; }
        for (int i = 0; i < 2; i++) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.MUD_BRICKS.defaultBlockState()),
                player.getX() + x, y + level.random.nextDouble() * .1, player.getZ() + z, x * .05, .025, z * .05);
        var viewer = Minecraft.getInstance().player;
        if (timeline.payload.forming() && viewer != null && viewer.distanceToSqr(player) < 256) {
            var sound = switch (group) {
                case 0 -> SoundEvents.MUD_BRICKS_PLACE;
                case 1 -> SoundEvents.DEEPSLATE_BRICKS_PLACE;
                case 2 -> SoundEvents.DEEPSLATE_PLACE;
                case 3 -> SoundEvents.POLISHED_DEEPSLATE_PLACE;
                default -> SoundEvents.NETHERITE_BLOCK_HIT;
            };
            float volume = group == 4 ? .95f : .75f;
            float pitch = switch (group) {
                case 0 -> .72f;
                case 1 -> .83f;
                case 2 -> 1.08f;
                case 3 -> 1.18f;
                default -> .95f;
            };
            level.playLocalSound(player.getX(), y, player.getZ(), sound,
                    SoundSource.BLOCKS, volume, pitch, false);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current != level) { STATES.clear(); level = current; }
        if (current == null) return;
        if (Minecraft.getInstance().isPaused()) return;
        for (Timeline timeline : STATES.values()) {
            var state = timeline.payload;
            float age = current.getGameTime() - state.started();
            for (int group = 0; group < BONES.length; group++) {
                float at = state.forming() ? (group == 4 ? TerraArmorAnimation.MASK_START_TICKS + 1
                        : TerraArmorAnimation.groupDelay(group, seed(state)) + 1) : 3 + group * .8f;
                if (timeline.lastAge < at && age >= at && (state.forming()
                        || formationAge(state, current.getGameTime()) > TerraArmorAnimation.groupDelay(group, seed(state)) + 1)) dust(timeline, group);
            }
            timeline.lastAge = age;
        }
        STATES.values().removeIf(timeline -> !timeline.payload.forming()
                && current.getGameTime() - timeline.payload.started() > TerraArmorAnimation.DROP_TICKS
                || current.getGameTime() - timeline.payload.started() > 40 && current.getPlayerByUUID(timeline.payload.playerId()) == null);
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() == level) { STATES.clear(); level = null; }
    }
}
