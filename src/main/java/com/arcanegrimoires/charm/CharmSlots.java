package com.arcanegrimoires.charm;

import com.arcanegrimoires.data.Progression;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** Two rings and an amulet. Like the dimensional storage, they stay with their bearer after death. */
public final class CharmSlots extends SimpleContainer {
    public static final int RINGS = 2, AMULET = 2, SIZE = 3;
    private final Progression bearer;

    public CharmSlots(Progression bearer) {
        super(SIZE);
        this.bearer = bearer;
    }

    /** An amulet goes in its own slot, and the same ring does not count twice. */
    public static boolean accepts(Container slots, int slot, ItemStack stack) {
        if (!(stack.getItem() instanceof CharmItem item) || item.charm.amulet != (slot == AMULET)) return false;
        return slot == AMULET || !slots.getItem(1 - slot).is(item);
    }

    /** Where a charm used from the hand goes: a free slot, or the one it has to replace. */
    public static int target(Container slots, CharmItem item) {
        if (item.charm.amulet) return AMULET;
        for (int slot = 0; slot < RINGS; slot++) if (slots.getItem(slot).is(item)) return slot;
        return slots.getItem(0).isEmpty() || !slots.getItem(1).isEmpty() ? 0 : 1;
    }

    @Override public int getMaxStackSize() { return 1; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return accepts(this, slot, stack); }

    @Override
    public void setChanged() {
        super.setChanged();
        int worn = 0;
        for (int slot = 0; slot < SIZE; slot++) if (getItem(slot).getItem() instanceof CharmItem item) worn |= item.charm.bit();
        bearer.wear(worn);
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        return ContainerHelper.saveAllItems(new CompoundTag(), getItems(), registries);
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        var items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        for (int slot = 0; slot < SIZE; slot++) setItem(slot, items.get(slot));
    }

    public void copyFrom(CharmSlots other) {
        for (int slot = 0; slot < SIZE; slot++) setItem(slot, other.getItem(slot).copy());
    }
}
