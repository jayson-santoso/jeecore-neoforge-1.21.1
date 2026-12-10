package net.sonflowers.jeecore.gene.terragolem;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.sonflowers.jeecore.core.gene.Gene;
import net.sonflowers.jeecore.core.gene.GeneHelper;

public final class TerragolemWaterMovement {
    public static final double GRAVITY_MULTIPLIER = 0.5;
    public static final double MOVEMENT_MULTIPLIER = 0.65;

    private TerragolemWaterMovement() {}

    public static boolean isTerragolem(Entity entity) {
        return entity instanceof Player player && GeneHelper.getPlayerGene(player) == Gene.TERRAGOLEM;
    }

    public static boolean usesGroundMovement(Entity entity) {
        return entity instanceof Player player && player.isInWater() && !player.isInLava()
                && !player.isPassenger() && !player.getAbilities().flying && isTerragolem(player);
    }
}
