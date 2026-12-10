package net.sonflowers.jeecore.gene.terragolem.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.INBTSerializable;
import net.sonflowers.jeecore.gene.terragolem.server.TerragolemAbilityFuelManager;

/** Tracks partial beam fuel usage and migrates the old fuel inventory. */
public final class TerragolemFuelData implements INBTSerializable<CompoundTag> {
    private int heldFuelTicks;
    private CompoundTag legacyFuelInventory;

    public int heldFuelTicks() { return heldFuelTicks; }
    public void setHeldFuelTicks(int value) { heldFuelTicks = Math.max(0, value); }

    /** Returns items from saves that still have the removed fuel storage. */
    public void returnLegacyFuel(ServerPlayer player) {
        if (legacyFuelInventory == null) return;
        var items = legacyFuelInventory.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), items.getCompound(i));
            if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack);
        }
        legacyFuelInventory = null;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        if (legacyFuelInventory != null) tag.put("FuelInventory", legacyFuelInventory.copy());
        tag.putInt("HeldFuelTicks", heldFuelTicks);
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        legacyFuelInventory = tag.contains("FuelInventory", Tag.TAG_COMPOUND)
                ? tag.getCompound("FuelInventory").copy() : null;
        heldFuelTicks = Math.clamp(tag.getInt("HeldFuelTicks"), 0,
                TerragolemAbilityFuelManager.HOLD_TICKS_PER_HUNGER - 1);
    }
}
